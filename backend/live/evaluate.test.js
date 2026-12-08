const assert=require('node:assert/strict');
const test=require('node:test');
const {evaluate}=require('./evaluate');
const lat=21, lon=105;
const origin=[lat,lon], destination=[lat+.006,lon], t=1795000000;
const route=Array.from({length:31},(_,i)=>[lat+i*.0002,lon,t+i*20,4]);
const routes=[{origin,destination,route,history:[route,route,route]}];
const fields=points=>points.map(([a,b,time,speed])=>({field1:a,field2:b,field3:speed,created_at:new Date(time*1000).toISOString()}));
const reason=points=>evaluate(fields(points),routes).episode?.reason;
test('ordinary trip, duplicate GPS and arrival',()=>{
  assert.equal(reason(route),undefined);
  const detour=route.slice(0,9);
  const stray=[lat+.0018,lon+.0005,t+180,4];
  assert.equal(reason([...detour,stray,stray]),undefined);
  const off=[...detour,stray,[lat+.002,lon+.0005,t+200,4]];
  assert.equal(reason(off),'OFF_ROUTE');
  assert.equal(reason([...off,...route.slice(11)]),undefined);
});
test('sustained fast travel, slow progress and a sustained stop',()=>{
  assert.equal(reason(route.slice(0,21).map(([a,b,time])=>[a,b,t+(time-t)/2,8])),'FAST');
  assert.equal(reason(route.slice(0,20).map(([a,b,time])=>[a,b,t+(time-t)*2,2])),'SLOW');
  const p=route[10];
  assert.equal(reason([...route.slice(0,11),...Array.from({length:15},(_,i)=>[p[0],p[1],p[2]+(i+1)*20,0])]),'STOPPED');
});
