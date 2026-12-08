/* Run from the project with Node.js while testing the A7680C over 4G. */
const http = require("node:http");
const https = require("node:https");
const tls = require("node:tls");
const { X509Certificate } = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const { spawn } = require("node:child_process");
const { createInterface } = require("node:readline");
const { setTimeout: delay } = require("node:timers/promises");

const root = path.resolve(__dirname, "..");
const header = path.join(root, "hardware/include/live_config.h");
const caFile = path.join(root, "hardware/include/tracker-ca.pem");
const backendPort = Number(process.env.PORT || 3000);
const commandPath = "/api/live/sms";

function forward(req, res) {
  const poll = req.method === "GET" && req.url === commandPath;
  const ack = req.method === "POST" && /^\/api\/live\/sms\/[a-f0-9]{24}-[12]\/sent$/.test(req.url);
  if (!poll && !ack) { res.writeHead(404).end(); return; }
  if (!req.headers["x-device-key"]) { res.writeHead(403).end(); return; }
  const upstream = http.request({
    hostname: "127.0.0.1", port: backendPort, method: req.method, path: req.url,
    headers: { "X-Device-Key": req.headers["x-device-key"] }, timeout: 6000
  }, reply => {
    res.writeHead(reply.statusCode, { "Content-Type": "text/plain", "Cache-Control": "no-store" });
    reply.pipe(res);
  });
  upstream.on("timeout", () => upstream.destroy());
  upstream.on("error", () => res.writeHead(502).end());
  upstream.end();
}

let trusted;
function trustedCAs() {
  if (!trusted) {
    const pems = typeof tls.getCACertificates === "function"
      ? [...tls.getCACertificates("default"), ...tls.getCACertificates("system")]
      : tls.rootCertificates;
    trusted = [...new Set(pems)].map(pem => new X509Certificate(pem)).filter(cert => cert.ca);
  }
  return trusted;
}

function probeTLS(url, key, ca) {
  return new Promise((resolve, reject) => {
    const req = https.get(url + commandPath, {
      agent: false, ca, rejectUnauthorized: true, minVersion: "TLSv1.2", maxVersion: "TLSv1.2",
      headers: {"X-Device-Key": key}, timeout: 6000
    }, res => {
      try {
        if (res.statusCode !== 403) throw Error("HTTPS returned " + res.statusCode);
        resolve(res.socket.getPeerCertificate(true));
      } catch (error) { reject(error); }
      res.resume();
    });
    req.on("timeout", () => req.destroy(new Error("HTTPS timeout")));
    req.on("error", reject);
  });
}

async function checkEndpoint(url, key) {
  const roots = trustedCAs();
  const asPEM = cert => cert.toString();
  let peer = await probeTLS(url, key, roots.map(asPEM));
  const seen = new Set();
  while (peer?.raw && !seen.has(peer.fingerprint256)) {
    seen.add(peer.fingerprint256);
    const cert = new X509Certificate(peer.raw);
    const match = roots.find(root => root.fingerprint256 === cert.fingerprint256 ||
      (cert.checkIssued(root) && cert.verify(root.publicKey)));
    if (match && await accepts([match])) return match.toString();
    peer = peer.issuerCertificate;
  }

  // OpenSSL can validate a different path from the chain returned by the peer.
  // Find a trust anchor by repeating a fresh verified handshake with fewer CAs.
  let candidates = roots;
  while (candidates.length > 1) {
    const mid = Math.ceil(candidates.length / 2);
    const first = candidates.slice(0, mid);
    candidates = await accepts(first) ? first : candidates.slice(mid);
  }
  if (!candidates.length || !await accepts(candidates)) throw Error("No single trusted CA validated this TLS 1.2 endpoint");
  return candidates[0].toString();

  async function accepts(certs) {
    try { await probeTLS(url, key, certs.map(asPEM)); return true; }
    catch (err) {
      if (["UNABLE_TO_VERIFY_LEAF_SIGNATURE","UNABLE_TO_GET_ISSUER_CERT_LOCALLY",
           "UNABLE_TO_GET_ISSUER_CERT","SELF_SIGNED_CERT_IN_CHAIN","DEPTH_ZERO_SELF_SIGNED_CERT"].includes(err.code)) return false;
      throw err;
    }
  }
}

async function run() {
  const config = fs.readFileSync(header, "utf8");
  if (!/^#define LIVE_DEVICE_TOKEN "[^"]+"/m.test(config)) throw Error("Thieu LIVE_DEVICE_TOKEN");
  const probe = await fetch("http://127.0.0.1:" + backendPort + commandPath, {signal:AbortSignal.timeout(5000)});
  if (probe.status !== 403) throw Error("Backend SMS chua san sang.");
  const proxy = http.createServer(forward);
  await new Promise((ok, fail) => {proxy.once("error", fail); proxy.listen(0,"127.0.0.1",ok);});
  const target = "http://127.0.0.1:" + proxy.address().port;
  const tunnel = spawn(process.env.CLOUDFLARED_PATH || "cloudflared", ["tunnel","--url",target], {windowsHide:true});
  // Keep cloudflared's own diagnostic output visible even if it exits immediately.
  tunnel.stderr.pipe(process.stderr, {end:false});
  function close() { tunnel.kill(); proxy.close(); }
  process.once("SIGINT",close);
  process.once("SIGTERM",close);
  tunnel.once("exit", () => proxy.close());
  try {
    const url = await new Promise((resolve,reject) => {
      const timer=setTimeout(()=>reject(Error("Cloudflare chua cap URL sau 90 giay")),90000);
      function fail(e) {clearTimeout(timer); reject(e);}
      let lastError = "";
      tunnel.once("error",fail);
      // "close" fires after stdout/stderr are drained, so fast failures retain the diagnostic line.
      tunnel.once("close",code=>fail(Error("cloudflared exited: "+code+(lastError ? " - "+lastError : ""))));
      for (const stream of [tunnel.stdout,tunnel.stderr]) {
        createInterface({input:stream}).on("line",line=>{
          if (/\bERR\b|failed to request quick tunnel/i.test(line)) lastError = line.slice(-350);
          const match=line.match(/https:\/\/[a-z0-9-]+\.trycloudflare\.com\b/);
          if (match && new URL(match[0]).hostname !== "api.trycloudflare.com") {clearTimeout(timer); resolve(match[0]);}
        });
      }
    });
    console.log("Dang kiem tra TLS 1.2:", url);
    let pem;
    for (let attempt=0; attempt<15; attempt++) {
      try {pem=await checkEndpoint(url,"connectivity-probe"); break;}
      catch (err) {if(attempt===14) throw err; await delay(2000);}
    }
    const updated=config.replace(/^#define LIVE_BACKEND_URL "[^"]*"/m,'#define LIVE_BACKEND_URL "'+url+'"')
      .replace(/^#define LIVE_CA_CERT "[^"]*"/m,'#define LIVE_CA_CERT "tracker-ca.pem"');
    if (!updated.includes('"'+url+'"') || !updated.includes('"tracker-ca.pem"')) throw Error("Sai dinh dang live_config.h");
    fs.writeFileSync(caFile,pem+"\n");
    fs.writeFileSync(header+".tmp",updated);
    fs.renameSync(header+".tmp",header);
    console.log("HTTPS da kiem tra:",url,"\nDa cap nhat:",header,"\nCA cho modem:",caFile,"\nGiu cua so nay mo trong khi thu.");
  } catch (error) {close();throw error;}
}
module.exports = {checkEndpoint};
if (require.main === module) run().catch(err=>{console.error(err.message || err.code || String(err));process.exitCode=1;});
