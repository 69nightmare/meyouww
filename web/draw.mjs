import {api,run,hex,me} from './api.mjs'
import {$,btn,icon,modal,handle,note,page,choices,stickerGrid,whity,sheet,title} from './ui.mjs'
const clamp=n=>Math.min(1000,Math.max(0,Math.round(n)))
const dot=(x,y)=>({x:clamp(x),y:clamp(y*1000/420)})
export async function renderDrawing(drawing){
 if(!Array.isArray(drawing.marks)||!drawing.marks.length)throw Error('Missing drawing')
 const c=document.createElement('canvas')
 c.width=1000;c.height=420
 const g=c.getContext('2d')
 g.lineCap=g.lineJoin='round'
 for(const m of drawing.marks.slice(0,24)){
  const first=m.points[0]
  const y=p=>m.rowY==null?clamp(p.y)*.42:m.rowY*.42+(p.y-first.y)*(m.aspect||420)/1000
  g.globalCompositeOperation=m.eraser?'destination-out':'source-over'
  if(m.sticker){
   const el=document.createElement('div')
   el.innerHTML=whity(m.sticker.replace(/^whity:/,''))
   const img=$('img',el);img.loading='eager';await img.decode()
   g.save();g.translate(clamp(first.x),y(first));g.rotate((m.rotation||0)*Math.PI/180)
   const w=Math.min(240,m.stickerSize||60)*2.5,h=w*img.naturalHeight/img.naturalWidth
   g.drawImage(img,-w/2,-h/2,w,h);g.restore()
  }else{
   g.lineWidth=Math.min(12,m.width||3)*(m.eraser?7.5:2.5)
   g.strokeStyle='#'+((m.color??0xffbe326c)&0xffffff).toString(16).padStart(6,'0')
   g.beginPath();g.moveTo(clamp(first.x),y(first))
   for(const p of m.points.slice(0,192))g.lineTo(clamp(p.x)+.01,y(p))
   g.stroke()
  }
 }
 return c.toDataURL()
}
export function paint(c,tools,send,exit,wall=false){
 c.width=wall?900:1000;c.height=wall?1440:420
 const g=c.getContext('2d',{willReadFrequently:true}),undo=[]
 const snapshot=()=>g.getImageData(0,0,c.width,c.height)
 const keep=frame=>{undo.push({frame,marks:marks.slice()});if(undo.length>8)undo.shift()}
 let last,erasing=false,placed,marks=[]
 tools.className='brushes row'
 tools.innerHTML='<input aria-label="Ink color" type="color" value="#b03656"><input type="range" min="2" max="64" value="9" aria-label="Brush width">'+
  btn('pen',icon('draw')+' Pen','chosen')+btn('erase','Eraser')+btn('undo','Undo')+btn('reset','Reset')+btn('stick','Whity')+
  '<div class="adjust row" hidden><input aria-label="Sticker size" type="range" min="64" max="600" value="220"><input aria-label="Rotate sticker" type="range" min="-180" max="180" value="0">'+btn('apply','Place')+'</div>'+
  (wall?btn('save','Save PNG'):btn('exit','Cancel'))+btn('send',wall?'Send wallpaper':'Send drawing','primary')
 const color=$('[type=color]',tools),width=$('[type=range]',tools),adjust=$('.adjust',tools),[size,angle]=adjust.querySelectorAll('input')
 function render(){
  if(!placed)return
  const {img,before,x,y}=placed
  g.putImageData(before,0,0);g.save();g.globalCompositeOperation='source-over'
  g.translate(x,y);g.rotate(angle.value*Math.PI/180)
  const w=+size.value,h=w*img.height/img.width
  g.drawImage(img,-w/2,-h/2,w,h);g.restore()
 }
 function commit(){
  if(placed){
   keep(placed.before)
   if(!wall)marks.push({points:[dot(placed.x,placed.y)],sticker:'whity:'+placed.s,stickerSize:Math.round(size.value*.4),rotation:(+angle.value+360)%360})
   placed=null;adjust.hidden=true
  }
 }
 size.oninput=angle.oninput=render
 const point=e=>{const r=c.getBoundingClientRect();return [(e.clientX-r.left)*c.width/r.width,(e.clientY-r.top)*c.height/r.height]}
 function move(e){
  if(!last||!e.isPrimary)return
  const [x,y]=point(e)
  if(placed){placed.x=x;placed.y=y;render();return}
  if(!wall)marks.at(-1).points.push(dot(x,y))
  g.globalCompositeOperation=erasing?'destination-out':'source-over'
  g.lineCap=g.lineJoin='round';g.lineWidth=+width.value;g.strokeStyle=color.value
  g.beginPath();g.moveTo(...last);g.lineTo(x+.01,y);g.stroke();last=[x,y]
 }
 c.onpointerdown=e=>{if(!e.isPrimary)return;c.setPointerCapture(e.pointerId);last=point(e);if(!placed){
   keep(snapshot())
   if(!wall)marks.push({points:[],width:Math.max(1,Math.min(12,Math.round(width.value/(erasing?7.5:2.5)))),color:parseInt(color.value.slice(1),16)|0xff000000,eraser:erasing})
  }
  move(e)}
 c.onpointermove=move
 c.onlostpointercapture=c.onpointercancel=c.onpointerup=()=>last=null
 function image(){
  const out=document.createElement('canvas')
  out.width=c.width;out.height=c.height
  const ctx=out.getContext('2d');ctx.fillStyle='#fff3da';ctx.fillRect(0,0,out.width,out.height);ctx.drawImage(c,0,0)
  return out
 }
 handle(tools,async a=>{
  commit()
  if(a==='pen'||a==='erase'){
   erasing=a==='erase'
   $('[data-act=pen]',tools).classList.toggle('chosen',!erasing)
   $('[data-act=erase]',tools).classList.toggle('chosen',erasing)
  }
  if(a==='reset'){keep(snapshot());marks=[];g.clearRect(0,0,c.width,c.height)}
  if(a==='undo'&&undo.length){const prev=undo.pop();marks=prev.marks;g.putImageData(prev.frame,0,0)}
  if(a==='stick')modal('Place Whity',stickerGrid(),async(_,s,b)=>{
   const img=$('img',b);await img.decode()
   placed={img,s,x:c.width/2,y:c.height/2,before:snapshot()};adjust.hidden=false;sheet.close();render();note('Drag Whity, change size or rotate, then choose Place.')
  })
  if(a==='exit')exit()
  if(a==='save'){const link=document.createElement('a');link.download='Meyouww.png';link.href=image().toDataURL();link.click()}
  if(a==='send'){
   if(!undo.length||(!wall&&!marks.length))throw Error('Make a mark or place Whity first.')
   const layers=marks.length>24?undefined:marks.map(m=>{
    const points=m.points.length<=192?m.points:Array.from({length:192},(_,i)=>m.points[Math.round(i*(m.points.length-1)/191)])
    return {...m,points,rowY:points[0].y,aspect:420}
   })
   await send(wall?image():c,layers)
  }
 })
}
export function studio({friends}){
 page.innerHTML=title('Sketchbook','Draw with a finger, stylus or mouse. Save a picture or send it to a friend’s Android phone.')+
 '<div class="studio"><canvas aria-label="Drawing paper"></canvas><div class="controls"></div></div>'
 paint($('canvas',page),$('.controls',page),c=>{
  modal('Send a wallpaper',friends.length?'<form><label>Friend<select name="friend">'+choices(friends)+'</select></label><label>Screen<select name="screen"><option value="home">Home</option><option value="lock">Lock</option><option value="both">Both</option></select></label><p>Their wallpaper permissions apply. Wallpapers are uploaded to Meyouww storage separately from encrypted chats.</p><button class="primary">Send wallpaper</button></form>':'<p>Add a friend first.</p>',null,async data=>{
   const path=me.id+'/'+crypto.randomUUID()+'.png',blob=await new Promise(ok=>c.toBlob(ok))
   const digest=hex(await crypto.subtle.digest('SHA-256',await blob.arrayBuffer()))
   await api('storage/v1/object/wallpapers/'+path,blob)
   let r
   try{r=await run('create_wallpaper_command',{p_recipient:data.get('friend'),p_target:data.get('screen'),p_path:path,p_mime:blob.type,p_width:c.width,p_height:c.height,p_bytes:blob.size,p_sha256:digest,p_is_doodle:true,p_apply_local:null})}catch(e){
    if(!e.status||e.status<500)await api('storage/v1/object/wallpapers',{prefixes:[path]},'DELETE').catch(()=>{})
    throw e
   }
   sheet.close();note('Wallpaper '+r.status)
  })
 },null,true)
}
