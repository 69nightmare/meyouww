// The Android app's rules (core/calls CallRepository.kt), so both sides of a call behave alike.
//
// WebRTC measures the line all the time and fits the picture to it by itself, many times a second. These rules only
// say what a call may use at most: less for each picture when many people are in it. They must never follow the measured
// speed. WebRTC can't measure more than it is allowed to send, so a limit set after one short dip kept the picture
// small and the "weak signal" on for good, on any line.
export const tiers=[
 {name:'low',height:360,fps:20,kbps:450},
 {name:'medium',height:480,fps:30,kbps:1000},
 {name:'hd',height:720,fps:30,kbps:2500}]
export const choose=({peers=1})=>peers>=5?0:peers>=3?1:2
/** How tall a picture the measured speed can fill smoothly. Only its size: the speed itself stays free to grow. */
export const fits=({bps=0})=>!bps?720:bps<260000?240:bps<600000?360:bps<1100000?480:720
/** Smaller at once, before the picture stutters. Bigger after two readings, straight to what fits. */
export function sized(){
 let height=720,good=0
 return next=>{
  if(next<=height){height=next;good=0}else if(++good>=2){height=next;good=0}
  return height
 }
}
/** WebRTC starts carefully, with a blurry first half minute. Ask a browser to start where most lines are. */
export const eager=sdp=>sdp.replace(/^(a=fmtp:(\d+) )(.*)$/gm,(line,head,id,rest)=>new RegExp('^a=rtpmap:'+id+' (VP8|VP9|H264|AV1)/','m').test(sdp)&&!/x-google-start/.test(rest)?head+rest+';x-google-start-bitrate=1500':line).replace(/^(a=rtpmap:(\d+) VP8\/90000)(\r?)$/gm,(line,map,id,cr)=>new RegExp('^a=fmtp:'+id+' ','m').test(sdp)?line:map+cr+'\na=fmtp:'+id+' x-google-start-bitrate=1500'+cr)
/** Voice in kbit/s. On a very slow line 64 would leave nothing for the picture. */
export const voice=({bps=0})=>bps>0&&bps<200000?24:bps>0&&bps<450000?32:64
/** One reading that something is really wrong: packets get lost, arrive late, or the picture has almost no room. */
export const poor=({bps=0,loss=0,rtt=0,limited=false})=>loss>.1||rtt>.8||(limited&&bps>0&&bps<250000)
/** "Weak signal" shows after three bad readings in a row, and goes after two good ones. */
export function patient(){
 let bad=0,good=0,weak=false
 return now=>{
  if(now){good=0;if(++bad>=3)weak=true}else{bad=0;if(++good>=2)weak=false}
  return weak
 }
}
export const retryDelays=[1200,2500,4000,6000,8000,8000,8000,8000]
export const patience=55000
