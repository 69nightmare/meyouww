// The string between two paper cups. The same numbers as the Android app (core/calls CallString.kt).
/** How far the string hangs, as a part of its length. */
export function towards(phase,t){
 return phase==='live'?.03:phase==='weak'?.17+.02*Math.sin(t*1.3):phase==='lost'?.3+.03*Math.sin(t*1.1):
  phase==='connecting'?.13+.07*Math.sin(t*3.2):.2+.035*Math.sin(t*1.6)
}
/** How strongly it trembles, in px: in bursts while it rings, with the voices once connected. */
export function tremble(phase,t,them,you){
 if(phase==='live'||phase==='weak')return Math.min(1,Math.max(them,you)*2.4)*15
 if(phase==='connecting'||phase==='lost')return 0
 const at=t%2.6
 return at<1.1?7*Math.sin(at/1.1*Math.PI):0
}
const N=30
export function points(a,b,{t,phase,sag,them=0,you=0,still=false}){
 const dx=b.x-a.x,dy=b.y-a.y,l=Math.hypot(dx,dy)||1,nx=-dy/l,ny=dx/l,amp=still?0:tremble(phase,t,them,you),way=you>them?-1:1
 return Array.from({length:N+1},(_,i)=>{
  // The waves run from whoever speaks to whoever listens.
  const u=i/N,w=amp*Math.sin(Math.PI*u)*Math.sin(2*Math.PI*(l/90*u-way*t*2.4)),drop=sag*l*4*u*(1-u)
  return {x:a.x+dx*u+nx*w,y:a.y+dy*u+ny*w+drop}
 })
}
export const string=(a,b,how)=>'M'+points(a,b,how).map(p=>p.x.toFixed(1)+' '+p.y.toFixed(1)).join('L')
