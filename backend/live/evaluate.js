const METRES = 111195;
const cos = lat => Math.cos(lat * Math.PI / 180);
function distance(a, b) {
  return METRES * Math.hypot(a[0]-b[0], (a[1]-b[1])*cos(a[0]));
}
function nearest(p, line) {
  let best = Infinity;
  for (let i = 1; i < line.length; i++) {
    const a = line[i-1], b = line[i], k = cos(p[0]);
    const x = (a[1]-p[1])*k, y = a[0]-p[0];
    const dx = (b[1]-a[1])*k, dy = b[0]-a[0];
    const t = Math.max(0, Math.min(1, -(x*dx+y*dy)/(dx*dx+dy*dy || 1)));
    best = Math.min(best, METRES*Math.hypot(x+t*dx,y+t*dy));
  }
  return best;
}
function localLimits(p, group) {
  const speeds = [], arrivals = [], stops = [];
  for (const trip of group.history) {
    const near = trip.filter(q => distance(p,q) <= 35);
    if (!near.length) continue;
    speeds.push(Math.max(...near.map(q => q[3])));
    arrivals.push(near.at(-1)[2]-trip[0][2]);
    stops.push(near.at(-1)[2]-near[0][2]);
  }
  if (speeds.length < 3) return null;
  const upper = values => values.sort((a,b) => a-b)[Math.ceil(values.length*0.9)-1];
  return {speed: upper(speeds)+1, elapsed: upper(arrivals)+120, stop: Math.max(120,upper(stops)+60)};
}

function evaluate(feeds, routes) {
  let candidates = [], origin = null, departed = false, previous = null;
  let stoppedPreviously = false, fastDistance = 0;
  let start, stationary, fast, outside = 0, inside = 0, off = false;
  let episode = null;
  for (const row of feeds) {
    if ([row.field1,row.field2,row.field3].some(v => v == null || String(v).trim() === '')) continue;
    const p = [+row.field1,+row.field2,Date.parse(row.created_at)/1000,+row.field3];
    if (!p.every(Number.isFinite) || Math.abs(p[0])>90 || Math.abs(p[1])>180 || (!p[0] && !p[1]) || p[3]<0 || p[3]>130) continue;
    const gap = previous ? p[2]-previous[2] : Infinity;
    if (gap <= 0 || (gap < 90 && distance(p,previous)/gap > 36)) continue;
    const step = previous ? distance(previous,p) : 0;
    previous = p;
    if (gap > 90) {
      candidates = []; departed = false; episode = null; stationary = fast = null;
      outside = inside = 0; off = false; stoppedPreviously = false;
    }
    if (!candidates.length || (departed && distance(p,candidates[0].destination)<=35)) {
      candidates = routes.filter(r => distance(p,r.origin)<=35);
      origin = candidates[0]?.origin;
      departed = false; episode = null; stationary = fast = null; outside = inside = 0; off = false; stoppedPreviously = false;
    }
    if (!candidates.length) continue;
    if (distance(p,origin)<=35 && !departed) { start=p[2]; continue; }
    departed = true;
    const ranked = candidates.map(r => ({r,d:nearest(p,r.route)})).sort((a,b)=>a.d-b.d);
    const d = ranked[0].d;
    outside = d>15 ? outside+1 : 0;
    inside = d<=15 ? inside+1 : 0;
    if (outside>=2) off=true;
    if (inside>=2) off=false;
    if (!stationary || distance(p,stationary)>12 || p[3]>2) {
      if (stoppedPreviously) start += p[2]-stationary[2];
      stationary=p;
      stoppedPreviously=false;
    }
    const limits = localLimits(p,ranked[0].r);
    if (!limits || p[3]<=limits.speed || d>15) fast=null;
    else if (!fast) {fast=p; fastDistance=0;}
    else fastDistance+=step;
    let reason=null;
    if (off) reason='OFF_ROUTE';
    else if (limits && d<=15) {
      if (p[2]-stationary[2]>=limits.stop) {reason='STOPPED'; stoppedPreviously=true;}
      else if (fast && p[2]-fast[2]>=60 && fastDistance*3.6/(p[2]-fast[2])>=limits.speed) reason='FAST';
      else if (p[3]>0.8 && p[2]-start>limits.elapsed && p[2]-stationary[2]<30) reason='SLOW';
    }
    // Keep an open off-route episode through one returning fix, but only refresh
    // its SMS eligibility on a fix that actually confirms the deviation.
    if (off && d<=15) continue;
    if (reason) {
      if (!episode) episode={since:p[2]};
      Object.assign(episode,{reason,point:p});
    } else episode=null;
  }
  return {episode,last:previous};
}
module.exports={evaluate};
