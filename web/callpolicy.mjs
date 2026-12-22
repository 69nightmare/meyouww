// The Android app's rules (core/calls CallRepository.kt), so both sides of a call back off alike.
export const tiers=[
 {name:'saver',height:240,fps:8,kbps:200,voice:24},
 {name:'saver',height:240,fps:15,kbps:500,voice:32},
 {name:'low',height:360,fps:15,kbps:960,voice:64},
 {name:'medium',height:480,fps:30,kbps:940,voice:64},
 {name:'hd',height:720,fps:30,kbps:1940,voice:64}]
/** bps 0 means the browser hasn't measured it yet. */
export function choose({bps=0,loss=0,rtt=0,peers=1}){
 const under=n=>bps>0&&bps<n
 if(loss>.12||rtt>1.2||peers>=5||under(440000))return loss>.28||under(190000)?0:1
 if(loss>.07||rtt>.7||peers>=3||under(710000))return 2
 return loss>.04||peers>=2||under(1450000)?3:4
}
/** Step down at once. Step up only after the link has held for three readings. */
export function steady(){
 let level=4,good=0
 return next=>{
  if(next<=level){level=next;good=0}
  else if(++good>=3){level++;good=0}
  return level
 }
}
export const weak=({bps=0,loss=0,rtt=0})=>loss>.07||rtt>.7||(bps>0&&bps<440000)
export const retryDelays=[1200,2500,4000,6000,8000,8000,8000,8000]
export const patience=55000
