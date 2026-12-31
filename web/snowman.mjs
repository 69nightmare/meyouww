// Snow swept off the cards rolls into a ball under the finger; dropped on a snowy edge it stays there, and three of them make a snowman.
// The app does the same (Snowman.kt, SnowPile.kt), with the same numbers. All lengths are CSS pixels.
import {$,btn,esc,modal,sheet,note} from './ui.mjs'
import * as art from './snowman-data.mjs'
import {MAX,STANDING,isDone,isSecret,radii,heights,tall,rolling,withMan,settled,standsAt,flight} from './snowman-rules.mjs'
export {rolling}
const DENTS=[.4,.55,.10,1.7,.70,.08,2.9,.42,.12,4.1,.66,.09,5.3,.60,.07],KEY='mw-snowmen'
const paths=new Map(),path=d=>paths.get(d)||paths.set(d,new Path2D(d)).get(d)
const read=()=>{try{return settled(JSON.parse(localStorage.getItem(KEY)).filter(m=>typeof m.place==='string'&&Number.isFinite(m.x)&&Array.isArray(m.balls)&&m.balls.length&&m.balls.length<4&&m.balls.every(Number.isFinite)&&m.hat in art.hats&&m.scarf in art.scarfs),Date.now())}catch{return []}}
let men=read()
const keep=all=>{men=all;try{localStorage.setItem(KEY,JSON.stringify(men))}catch{}}
export const manAt=place=>men.find(m=>m.place===place)
export const melt=place=>keep(men.filter(m=>m.place!==place))
export function snowball(g,x,y,r,turn=0){
 if(r<1)return
 const c=g.createRadialGradient(x-r*.32,y-r*.38,0,x-r*.32,y-r*.38,r*1.45);c.addColorStop(0,'#fff');c.addColorStop(.55,'#f7faff');c.addColorStop(1,'#c4d6f1')
 g.fillStyle=c;g.beginPath();g.arc(x,y,r,0,7);g.fill();g.fillStyle='rgba(180,201,234,.55)'
 for(let i=0;i<DENTS.length;i+=3){const a=DENTS[i]+turn,w=r*DENTS[i+2];g.beginPath();g.ellipse(x+Math.sin(a)*DENTS[i+1]*r,y-Math.cos(a)*DENTS[i+1]*r,w,w*.6,0,0,7);g.fill()}
 g.strokeStyle='rgba(127,159,208,.6)';g.lineWidth=Math.max(1,r*.045);g.beginPath();g.arc(x,y,r,0,7);g.stroke()
}
/** Him, standing with the middle of his feet at x, y. `unit`: pixels to a length of his own; `time` in seconds; `squash` when a ball lands. */
export function draw(g,m,x,y,unit,{time=0,squash=0,waving=false}={}){
 const r=radii(m),h=heights(m);if(!r.length)return
 g.save();g.translate(x,y);g.fillStyle='rgba(53,80,126,.22)';g.beginPath();g.ellipse(0,0,r[0]*1.05*unit,r[0]*.16*unit,0,0,7);g.fill()
 g.scale(1+squash*.1,1-squash*.14);g.lineCap=g.lineJoin='round'
 const mid=i=>-h[i]*unit
 const piece=(d,at,k,fill,line,width,turn=0,px=0,py=0)=>{g.save();g.translate(0,at);g.scale(k,k);if(turn){g.translate(px,py);g.rotate(turn*Math.PI/180);g.translate(-px,-py)}
  if(fill){g.fillStyle=fill;g.fill(path(d))}if(line){g.strokeStyle=line;g.lineWidth=width;g.stroke(path(d))}g.restore()}
 const done=isDone(m),coal='#33262f'
 if(done){const k=r[1]*unit/100;piece(art.arms[0],mid(1),k,'','#8a5a3c',10,Math.sin(time*1.3)*2,-84,-14);piece(art.arms[1],mid(1),k,'','#8a5a3c',10,waving?-16+Math.sin(time*9)*13:Math.sin(time*1.3+1)*2,84,-14)}
 snowball(g,0,mid(0),r[0]*unit);if(r.length>1)snowball(g,0,mid(1),r[1]*unit,1.9)
 if(done){
  const b=r[1]*unit,dot=(x,y,s)=>{g.fillStyle=coal;g.beginPath();g.arc(x,y,s,0,7);g.fill()};for(const at of [.02,.42])dot(b*.04,mid(1)+b*at,b*.085);dot(0,mid(0)-r[0]*unit*.42,b*.09)
  const k=r[2]*unit/100,head=mid(2),hat=art.hats[m.hat],[,cloth,fold]=art.scarfs[m.scarf],wind=Math.sin(time*1.9)*5,all=(list,at)=>{for(const [d,fill,line,width] of list)piece(d,at,k,fill,line,width)}
  all(hat.behind,head);snowball(g,0,head,r[2]*unit,3.4);all(art.face,head)
  piece(art.scarf[2],head,k,fold,'',0,wind,44,94);piece(art.scarf[3],head,k,'',fold,7,wind,44,94);piece(art.scarf[0],head,k,cloth);piece(art.scarf[1],head,k,'',fold,6);all(hat.front,head-hat.up*k)
 }
 g.restore()
}
/** He in his field of snow. Also the picture that is shared. */
export function scene(g,w,h,m,time){
 const down=(list,a,b)=>{const c=g.createLinearGradient(0,a,0,b);list.forEach((x,i)=>c.addColorStop(i/(list.length-1),x));return c}
 g.fillStyle=down(['#8fc3f5','#cfe6ff','#ffeff4'],0,h);g.fillRect(0,0,w,h)
 for(const [y,rise,a,b] of [[.66,.07,'#e3efff','#c9ddf8'],[.78,-.05,'#fff','#d6e5fa']]){g.fillStyle=down([a,b],h*(y-rise),h);g.beginPath();g.moveTo(0,h*y);g.bezierCurveTo(w*.3,h*(y-rise),w*.6,h*(y+rise),w,h*(y-rise*.4));g.lineTo(w,h);g.lineTo(0,h);g.fill()}
 if(m.balls.length)draw(g,m,w/2,h*.9,h*.74/Math.max(tall(m),70),{time,waving:isDone(m)&&Math.sin(time*.7)>.2})
 g.fillStyle='rgba(255,255,255,.95)'
 for(let i=0;i<34;i++){const near=i%3,y=(time*(.05+near*.03)+i*.618034)%1*1.1-.05,x=i*.7548777%1+Math.sin(time*.8+i)*.012;g.beginPath();g.arc(x*w,y*h,(1.2+near*.9)*h/232,0,7);g.fill()}
}
const sized=(canvas,w,h)=>{const d=Math.min(2,devicePixelRatio||1);canvas.width=w*d;canvas.height=h*d;canvas.style.width=w+'px';canvas.style.height=h+'px';const g=canvas.getContext('2d');g.setTransform(d,0,0,d,0,0);return g}
/** Stands the snowman of this edge on it, if it has one. `l`: the edge, see snow.mjs. A card carries him along; for a bar he is on the page. */
export function stand(el,l,lift){
 const m=manAt(l.key)
 if(!m||!l.here){l.man?.remove();l.man=null;return}
 if(!l.man){
  const box=l.man=document.createElement('div');box.innerHTML='<span class="says" role="status" hidden></span><button type="button"><canvas aria-hidden="true"></canvas></button>'
  const b=$('button',box);b.onpointerdown=e=>{const now=manAt(l.key);if(now&&isSecret(now)&&e.button===0)lift(l,e,now.balls[0])}
  // The card behind him may be a button as well.
  b.onclick=e=>{e.stopPropagation();const now=manAt(l.key);if(!now)return;if(isSecret(now))return liven(l);open(l.key)}
 }
 const box=l.man,width=l.r.width,x=standsAt(m.x,width,l.corner),wide=l.bar?innerWidth:width,from=l.bar?l.r.left+x:x
 box.className='snowman'+(l.bar?' onbar':'')+(isSecret(m)?' lone':'')
 if(!box.isConnected)(l.bar?$('#workspace'):el).append(box)
 box.style.left=from+'px';box.style.top=(l.bar?l.r.top:0)+l.p.edge(Math.min(l.p.snow.length-1,Math.round(x/5)),l.corner)-1+'px'
 // What he says stays on the card.
 const says=Math.min(Math.max(-100,6-from),wide-206-from);box.style.setProperty('--says',says+'px');box.style.setProperty('--tail',-says-8+'px');box.style.setProperty('--tall',tall(m)*STANDING+8+'px')
 $('button',box).setAttribute('aria-label',isSecret(m)?art.words.ball:art.words.title);paint(l)
}
const WIDE=96,LIVELY=4200
/** Draws him. He moves for a while after something landed on him or he was tapped, and stands still otherwise. */
function paint(l){
 const m=manAt(l.key),c=l.man&&$('canvas',l.man);if(!m||!c)return
 const h=Math.ceil(Math.max(44,tall(m)*STANDING+6)),t=l.lively?performance.now()-l.lively:-1,moving=t>=0&&t<LIVELY
 if(c.h!==h){c.h=h;c.g=sized(c,WIDE,h)}
 c.g.clearRect(0,0,WIDE,h);draw(c.g,m,WIDE/2,h-4,STANDING,{time:moving?t/1000:0,squash:moving&&t<900?Math.exp(-t*.006)*Math.cos(t*.022):0,waving:moving&&isDone(m)})
 if(moving&&l.man.isConnected&&!l.frame)l.frame=requestAnimationFrame(()=>{l.frame=0;paint(l)})
}
const liven=l=>{l.lively=performance.now();paint(l)}
/** A ball let go at `from` goes to the edge `l`, or out of the page when there is none below it. */
export async function send(layer,snow,from,l){
 const r=snow.r,m=l&&manAt(l.key),x=l&&(m?standsAt(m.x,l.r.width,l.corner):standsAt(from.x-l.r.left,l.r.width,l.corner)),to=l?{x:l.r.left+x,y:l.r.top-(m?heights(m).at(-1)+radii(m).at(-1):0)*STANDING-r*.8}:{x:from.x,y:innerHeight+80}
 const c=layer.appendChild(document.createElement('canvas')),size=r*2+4,way=flight(from,to);c.className='snowball';snowball(sized(c,size,size),size/2,size/2,r,snow.turn)
 await c.animate(Array.from({length:25},(_,i)=>{const [px,py]=way.at(i/24);return {transform:'translate('+(px-size/2).toFixed(1)+'px,'+(py-size/2).toFixed(1)+'px) rotate('+((px-from.x)/r).toFixed(3)+'rad)'}}),{duration:way.ms,fill:'both'}).finished.catch(()=>{})
 c.remove();if(!l)return
 const whole=m&&isDone(m);keep(withMan(men,l.key,x,r,Date.now()));try{navigator.vibrate?.(20)}catch{}
 return {to,key:l.key,settle(now){
  liven(now);const m=manAt(l.key),s=now.man&&$('.says',now.man)
  // An easter egg: not a word before he has a belly.
  if(!m||!s||isSecret(m))return
  s.textContent=art.words[whole?'more':isDone(m)?'done':'belly'];s.hidden=false;clearTimeout(s.hush);s.hush=setTimeout(()=>{s.hidden=true},3800)
 }}
}
/** His own page: look at him, dress him, show him to somebody, or let him melt. */
function open(place){
 const man=()=>manAt(place),change=c=>{keep(men.map(m=>m.place===place?{...m,...c}:m));dispatchEvent(new Event('snowmen'))}
 const W=art.words,options=(kind,all)=>'<div class="'+kind+'" role="group" aria-label="'+(kind==='hats'?'Hat':W.scarf)+'">'+all+'</div>'
 modal(W.title,'<div class="manpage"><canvas class="field" role="img" aria-label="'+W.title+'"></canvas>'+(isDone(man())?
  options('hats',Object.entries(art.hats).map(([k,h])=>'<button type="button" data-act="hat:'+k+'" aria-label="'+esc(h.name)+'"><canvas aria-hidden="true"></canvas></button>').join(''))+
  options('scarfs',Object.entries(art.scarfs).map(([k,[n,c]])=>'<button type="button" data-act="scarf:'+k+'" aria-label="'+esc(n)+'"><i style="background:'+c+'"></i></button>').join(''))+btn('show',W.share,'primary'):'<p>'+W.how+'</p>')+btn('melt',W.melt,'light')+'</div>',async(a,v)=>{
   if(a==='hat'||a==='scarf'){change({[a]:v});return dress()}
   if(a==='melt'){melt(place);dispatchEvent(new Event('snowmen'));return sheet.close()}
   if(a==='show')return share(man())
  })
 const root=$('.manpage',sheet),field=$('.field',root),still=matchMedia('(prefers-reduced-motion:reduce)').matches||document.documentElement.dataset.motion!=='full',g=sized(field,Math.min(520,root.clientWidth),300)
 const dress=()=>{
  for(const b of root.querySelectorAll('[data-act^=hat],[data-act^=scarf]')){const [k,v]=b.dataset.act.split(':');b.setAttribute('aria-pressed',man()[k]===v);const c=$('canvas',b);if(c&&k==='hat')draw(sized(c,64,64),{...man(),hat:v,balls:[MAX,MAX,MAX]},32,63+82*.8,.8)}
  if(still)scene(g,field.clientWidth,300,man(),1.2)
 }
 const start=performance.now(),run=t=>{if(!field.isConnected||!sheet.open||!man())return;scene(g,field.clientWidth,300,man(),(t-start)/1000);requestAnimationFrame(run)}
 dress();if(!still)requestAnimationFrame(run)
}
async function share(man){
 const c=document.createElement('canvas');c.width=1080;c.height=1200;scene(c.getContext('2d'),1080,1200,man,1.2)
 const blob=await new Promise(ok=>c.toBlob(ok,'image/png')),file=new File([blob],'snowman.png',{type:'image/png'})
 if(navigator.canShare?.({files:[file]}))try{return await navigator.share({files:[file]})}catch(e){if(e.name==='AbortError')return}
 const a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download='snowman.png';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),9000);note('Saved as a picture. Send it in any chat.')
}
