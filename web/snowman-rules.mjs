// The rules of rolling and stacking, as in the app (Snowman.kt). No page needed, so they are easy to test.
export const MIN=9,MAX=32,STANDING=.86
const STEPS=[1,.77,.62],clamp=(n,a,b)=>Math.min(b,Math.max(a,n))
/** The snow of one roll. `start`: how big it already is, when a ball that lay there is pushed on. */
export function rolling(start=0){
 let snow=start*start,turn=0
 return {add(columns){snow+=columns*8},roll(far){if(this.r>1)turn+=far/this.r},get r(){return Math.min(MAX,Math.sqrt(snow))},get turn(){return turn},get big(){return this.r>=MIN}}
}
export const fresh={balls:[],hat:'top_hat',scarf:'pink'}
/** Before he has a belly he is a secret: a snowball that says nothing. */
export const isSecret=m=>m.balls.length<2
export const isDone=m=>m.balls.length===3
/** One more ball. A whole snowman gets rounder from it, where he is thinnest. */
export function withBall(m,ball){
 const b=clamp(ball,MIN,MAX),down=(x,y)=>y-x
 if(!isDone(m))return {...m,balls:[...m.balls,b].sort(down)}
 const i=m.balls.findIndex(x=>x<MAX-.5);if(i<0)return m
 return {...m,balls:m.balls.map((x,j)=>j===i?Math.min(MAX,Math.sqrt(x*x+b*b/2)):x).sort(down)}
}
export const radii=m=>m.balls.map((b,i)=>clamp(b,17,MAX)*STEPS[i])
export function heights(m){const r=radii(m);let y=0;return r.map((x,i)=>y+=i?(r[i-1]+x)*.8:x*.9)}
export const tall=m=>m.balls.length?heights(m).at(-1)+radii(m).at(-1)*(isDone(m)?2.8:1):0
/** The snowmen: {place, x, balls, hat, scarf, at}, one for each snowy edge at most, `x` along it from its left end. */
export const MOST=12
export const withMan=(men,place,x,ball,now)=>men.some(m=>m.place===place)?men.map(m=>m.place===place?withBall(m,ball):m):[...men,{...withBall(fresh,ball),place,x,at:now}].slice(-MOST)
/** A lone ball nobody comes back to melts after half a day. */
export const settled=(men,now)=>men.filter(m=>!isSecret(m)||now-m.at<=12*36e5)
/** The nearest place to `x` where a snowman has room, off the round corners. */
export const standsAt=(x,width,corner)=>{const side=Math.max(26,corner*.8);return width<side*2?width/2:clamp(x,side,width-side)}
/** The way of a ball let go: down with one hop. The further it falls, the longer it takes and the higher it hops. */
export function flight(from,to){
 const far=Math.min(1,Math.abs(to.y-from.y)/300),FALL=.64
 return {ms:400+550*far,at(t){const x=from.x+(to.x-from.x)*t;if(t<FALL)return [x,from.y+(to.y-from.y)*(t/FALL)**2];const hop=(t-FALL)/(1-FALL);return [x,to.y-(6+16*far)*4*hop*(1-hop)]}}
}
