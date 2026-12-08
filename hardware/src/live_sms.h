#pragma once
#include <Arduino.h>
#include <Preferences.h>
#include "tracker_ca_data.h"
#include "modem_http.h"

// Put deployment-specific defines in include/live_config.h (excluded from git).
#if __has_include("live_config.h")
#include "live_config.h"
#endif
#ifndef LIVE_BACKEND_URL
#define LIVE_BACKEND_URL ""
#endif
#ifndef LIVE_DEVICE_TOKEN
#define LIVE_DEVICE_TOKEN ""
#endif
#ifndef LIVE_CA_CERT
#define LIVE_CA_CERT ""
#endif

static Preferences smsStore;
static bool certificateVerified = false;
static bool smsReady = false;
static bool smsStoreOpen = false;

static void resetModemSession() {
  certificateVerified = false;
  smsReady = false;
}

#ifdef TRACKER_CERT_NAME
static bool certListed(Stream &modem, bool &present) {
  modem.println("AT+CCERTLIST");
  String listing = modemUntil(modem, "OK\r\n", 5000);
  if (!listing.endsWith("OK\r\n")) {
    Serial.print("CA list failed: ");
    Serial.println(listing.length() ? listing : "no modem response");
    return false;
  }
  present = listing.indexOf(String("\"") + TRACKER_CERT_NAME + "\"") >= 0;
  return true;
}

static bool ensureModemCA(Stream &modem) {
  if (certificateVerified) return true;
  bool present = false;
  if (!certListed(modem, present)) return false;
  if (!present) {
    size_t length = sizeof(trackerCert) - 1;
    modem.println(String("AT+CCERTDOWN=\"") + TRACKER_CERT_NAME + "\"," + String(length));
    String prompt = modemUntil(modem, ">", 5000);
    if (!prompt.endsWith(">")) {
      Serial.print("CA upload prompt failed: ");
      Serial.println(prompt.length() ? prompt : "no modem response");
      return false;
    }
    modem.write(reinterpret_cast<const uint8_t*>(trackerCert), length);
    String response = modemUntil(modem, "OK\r\n", 15000);
    if (!response.endsWith("OK\r\n")) {
      Serial.print("CA upload failed: ");
      Serial.println(response.length() ? response : "no modem response");
      return false;
    }
    if (!certListed(modem, present) || !present) return false;
  }
  certificateVerified = true;
  Serial.println("A7680C CA OK: " TRACKER_CERT_NAME);
  return true;
}
#else
#define TRACKER_CERT_NAME LIVE_CA_CERT
static bool ensureModemCA(Stream &) { return strlen(LIVE_CA_CERT) > 0; }
#endif

static String liveRequest(Stream &modem, const String &path, bool ack) {
  String result;
  modemOK(modem,"AT+HTTPTERM");
  if (!modemOK(modem,"AT+HTTPINIT")) return result;
  const String url=String(LIVE_BACKEND_URL)+"/api/live/sms"+path;
  if (modemOK(modem,"AT+HTTPPARA=\"SSLCFG\",1") &&
      modemOK(modem,"AT+HTTPPARA=\"URL\",\""+url+"\"") &&
      modemOK(modem,String("AT+HTTPPARA=\"USERDATA\",\"X-Device-Key: ")+LIVE_DEVICE_TOKEN+"\"")) {
    int status = 0, length = 0;
    if (httpAction(modem, ack ? 1 : 0, status, length)) {
      if (ack && status == 204) result = "ACK";
      if (!ack && status == 200 && !httpBody(modem, length, result)) {
        result = "";
        Serial.println("SMS response incomplete");
      }
    }
  }
  modemOK(modem,"AT+HTTPTERM");
  return result;
}

static void pollSms(Stream &modem) {
  if (!String(LIVE_BACKEND_URL).startsWith("https://") || !strlen(LIVE_DEVICE_TOKEN) || !strlen(LIVE_CA_CERT)) return;
  if (!smsStoreOpen) smsStoreOpen = smsStore.begin("live-sms", false);
  if (!smsStoreOpen) {
    Serial.println("SMS storage unavailable");
    return;
  }
  if (!smsReady) {
    smsReady=ensureModemCA(modem) && modemOK(modem,"AT+CSSLCFG=\"sslversion\",1,3") &&
          modemOK(modem,"AT+CSSLCFG=\"authmode\",1,1") &&
          modemOK(modem,String("AT+CSSLCFG=\"cacert\",1,\"")+TRACKER_CERT_NAME+"\"") &&
          modemOK(modem,"AT+CSSLCFG=\"enableSNI\",1,1");
    if (!smsReady) {
      Serial.println("SMS TLS setup failed");
      return;
    }
  }
  String ack=smsStore.getString("ack","");
  if (ack.length()) {
    if (liveRequest(modem,"/"+ack+"/sent",true)=="ACK") smsStore.remove("ack");
    return;
  }
  String body=liveRequest(modem,"",false);
  int a=body.indexOf('|'), b=body.indexOf('|',a+1);
  if (a!=26 || b<=a+1) return;
  String id=body.substring(0,a), phone=body.substring(a+1,b), message=body.substring(b+1);
  for (int i=0;i<24;i++) if (!isxdigit(id[i])) return;
  if (id[24]!='-' || (id[25]!='1' && id[25]!='2')) return;
  if (smsStore.getString("attempt","")==id || phone.length()>16 || phone.length()<9) return;
  for (unsigned i=0;i<phone.length();i++) if (!isdigit(phone[i]) && !(i==0 && phone[i]=='+')) return;
  if (!modemOK(modem,"AT+CMGF=1")) return;
  modem.println("AT+CMGS=\""+phone+"\"");
  if (!modemUntil(modem,">",5000).endsWith(">")) return;
  // A reset after Ctrl-Z leaves delivery uncertain. Never repeat an uncertain SMS.
  if (!smsStore.putString("attempt",id)) {modem.write(27);return;}
  modem.print(message);
  modem.write(26);
  String reply=modemUntil(modem,"OK\r\n",30000);
  if (reply.indexOf("+CMGS:")>=0 && reply.endsWith("OK\r\n")) {
    Serial.println("SMS accepted by modem");
    if (smsStore.putString("ack",id) && liveRequest(modem,"/"+id+"/sent",true)=="ACK") {
      smsStore.remove("ack");
    }
  }
  else if (reply.endsWith("ERROR\r\n") || reply.indexOf("+CMS ERROR:")>=0) {
    Serial.println("SMS send failed");
    smsStore.remove("attempt");
  } else Serial.println("SMS result unknown; keeping duplicate protection");
}
