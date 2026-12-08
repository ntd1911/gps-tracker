const express = require('express');
const {createHash, timingSafeEqual} = require('node:crypto');
const mongoose = require('mongoose');
const Alert = require('../models/Alert');
const Phone = require('../models/Phone');
const {evaluate} = require('./evaluate');

require('dotenv').config({path: require('node:path').join(__dirname, '../.env.live'), quiet: true});
const router = express.Router();
const deviceId = '3348114';
const userId = process.env.LIVE_PARENT_ID;
const token = process.env.LIVE_DEVICE_TOKEN;
const labels = {
  OFF_ROUTE:['Con đang lệch khỏi các tuyến thường đi.', 'Con dang lech khoi tuyen thuong di.'],
  STOPPED:['Con dừng ở một chỗ lâu hơn thường lệ.', 'Con dung lau hon thuong le.'],
  FAST:['Con đang di chuyển nhanh hơn thường lệ.', 'Con dang di nhanh hon thuong le.'],
  SLOW:['Con đến đoạn đường này chậm hơn thường lệ.', 'Con dang di cham hon thuong le.']
};
const scope = {userId,deviceId,type:'LIVE_TRIP'};
const fresh = () => new Date(Date.now()-75000);
let cached, expires=0;
let history;

async function getJSON(url,headers) {
  const res=await fetch(url,{headers,signal:AbortSignal.timeout(10000)});
  if (!res.ok) throw Error('HTTP '+res.status);
  return res.json();
}
async function tick() {
  if (!userId || mongoose.connection.readyState!==1) return;
  if (!cached || Date.now()>expires) {
    const base=process.env.AI_SERVICE_URL || 'http://127.0.0.1:8000';
    const data=await getJSON(base+'/live/routes',{'X-API-Key':process.env.AI_API_KEY || 'gps_tracker_ai_secret_key_2026'});
    if (data.channel!==deviceId) throw Error('Reference channel mismatch');
    cached=data.routes; expires=Date.now()+60000;
  }
  const url='https://api.thingspeak.com/channels/'+deviceId+'/feeds.json?results=';
  if (!history) history=(await getJSON(url+'8000')).feeds;
  const recent=(await getJSON(url+'100')).feeds;
  const latestId=history.at(-1)?.entry_id ?? 0;
  for (const row of recent) {
    if (row.entry_id<=latestId) continue;
    const previous=history.at(-1);
    if (previous && Date.parse(row.created_at)-Date.parse(previous.created_at)>90000) history=[];
    history.push(row);
  }
  await recordEvaluation(evaluate(history,cached));
}

async function recordEvaluation({episode,last}) {
  if (!last || last[2]*1000<fresh().getTime() || last[2]*1000>Date.now()+5000) return;
  const id=episode && createHash('sha256').update([deviceId,userId,episode.since].join(':')).digest('hex').slice(0,24);
  await Alert.updateMany({...scope,liveActive:true,...(id ? {_id:{$ne:id}} : {})},{$set:{liveActive:false}});
  if (!id) return;
  const [lat,lng,ts,speed]=episode.point;
  await Alert.updateOne({_id:id,...scope},{$setOnInsert:{createdAt:new Date(episode.since*1000),smsStage:1},
    $set:{liveActive:true,liveLast:new Date(ts*1000),liveReason:episode.reason,title:'Cảnh báo trong chuyến đi',
      description:labels[episode.reason][0],lat,lng,speed,severity:'MEDIUM'}},{upsert:true});
  // Advance only on a fix recorded at least three minutes after the modem accepted SMS 1.
  await Alert.updateOne({_id:id,liveActive:true,isRead:false,smsStage:0,firstSmsAt:{$lte:new Date(ts*1000-180000)},secondSmsAt:null},{$set:{smsStage:2}});
}
async function loop() {
  try {await tick();} catch(e) {console.warn('[live GPS]',e.message);}
  setTimeout(loop,15000).unref();
}

router.use((req,res,next)=>{
  const given=Buffer.from(req.get('X-Device-Key') || '');
  const expected=Buffer.from(token || '');
  if (!userId || !expected.length || expected.length!==given.length || !timingSafeEqual(expected,given)) return res.sendStatus(403);
  next();
});
router.get('/sms',async(req,res,next)=>{
  try {
    res.set('Cache-Control','no-store');
    const alert=await Alert.findOne({...scope,liveActive:true,isRead:false,liveLast:{$gte:fresh()},smsStage:{$in:[1,2]}});
    if (!alert) return res.sendStatus(204);
    const phone=await Phone.findOne({userId}).sort({createdAt:-1});
    const number=phone?.phoneNumber?.trim();
    if (!/^\+?\d{9,15}$/.test(number || '')) return res.sendStatus(204);
    const text=(alert.smsStage===2?'Nhac lai: ':'')+labels[alert.liveReason][1]+' Mo ung dung de xem vi tri.';
    res.type('text/plain').send([alert._id+'-'+alert.smsStage,number,text].join('|'));
  } catch(e){next(e);}
});
router.post('/sms/:id/sent',async(req,res,next)=>{
  try {
    const match=/^([a-f0-9]{24})-([12])$/.exec(req.params.id);
    if (!match) return res.sendStatus(400);
    const stage=Number(match[2]);
    await Alert.updateOne({...scope,_id:match[1],smsStage:stage},{$set:{smsStage:0,[stage===1?'firstSmsAt':'secondSmsAt']:new Date()}});
    res.sendStatus(204);
  } catch(e){next(e);}
});
module.exports={router,loop,recordEvaluation};
