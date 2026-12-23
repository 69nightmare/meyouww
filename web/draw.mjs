import {earn} from './pet.mjs'
import {api,rpc,run,hex,me} from './api.mjs'
import {saveWallpaper} from './walls.mjs'
import {waiting,$,btn,ib,icon,empty,esc,face,modal,handle,guard,note,page,choices,opt,stickerGrid,sheet,title,when} from './ui.mjs'
/** A page of paper: pen, eraser, photos and Whity. send(canvas, hasPhoto) gets the finished picture. */
function paint(c,tools,send){
 c.width=1080;c.height=1920
 const g=c.getContext('2d',{willReadFrequently:true}),undo=[]
 const snapshot=()=>g.getImageData(0,0,c.width,c.height)
 const keep=frame=>{undo.push(frame);if(undo.length>6)undo.shift()}
 let last,erasing=false,placed,photo=null
 tools.className='brushes row'
 tools.innerHTML='<input aria-label="Ink color" type="color" value="#b03656"><input type="range" min="2" max="76" value="11" aria-label="Brush width">'+
  btn('pen',icon('draw')+' Pen','chosen')+btn('erase',icon('eraser')+' Eraser')+btn('undo','Undo')+btn('reset','Reset')+btn('photo',icon('photo')+' Photo')+btn('stick',icon('sticker')+' Whity')+
  '<div class="adjust row" hidden><input aria-label="Sticker size" type="range" min="80" max="900" value="320"><input aria-label="Rotate sticker" type="range" min="-180" max="180" value="0">'+btn('apply','Place')+'</div>'+
  btn('save',icon('download')+' Save picture')+btn('send',icon('send')+' Send wallpaper','primary')+'<input type="file" accept="image/jpeg,image/png,image/webp" hidden>'
 const color=$('[type=color]',tools),width=$('[type=range]',tools),adjust=$('.adjust',tools),[size,angle]=adjust.querySelectorAll('input'),file=$('[type=file]',tools)
 function render(){
  if(!placed)return
  const {img,before,x,y}=placed
  g.putImageData(before,0,0);g.save();g.globalCompositeOperation='source-over'
  g.translate(x,y);g.rotate(angle.value*Math.PI/180)
  const w=+size.value,h=w*img.naturalHeight/img.naturalWidth
  g.drawImage(img,-w/2,-h/2,w,h);g.restore()
 }
 function commit(){if(placed){keep(placed.before);placed=null;adjust.hidden=true}}
 size.oninput=angle.oninput=render
 const point=e=>{const r=c.getBoundingClientRect();return [(e.clientX-r.left)*c.width/r.width,(e.clientY-r.top)*c.height/r.height]}
 function move(e){
  if(!last||!e.isPrimary)return
  const [x,y]=point(e)
  if(placed){placed.x=x;placed.y=y;render();return}
  g.globalCompositeOperation=erasing?'destination-out':'source-over'
  g.lineCap=g.lineJoin='round';g.lineWidth=+width.value;g.strokeStyle=color.value
  g.beginPath();g.moveTo(...last);g.lineTo(x+.01,y);g.stroke();last=[x,y]
 }
 c.onpointerdown=e=>{if(!e.isPrimary)return;c.setPointerCapture(e.pointerId);last=point(e);if(!placed)keep(snapshot());move(e)}
 c.onpointermove=move
 c.onlostpointercapture=c.onpointercancel=c.onpointerup=()=>last=null
 // The photo sits under the ink, so the eraser never rubs it out.
 file.onchange=()=>guard(async()=>{
  const f=file.files[0];file.value=''
  if(!f)return
  if(!['image/jpeg','image/png','image/webp'].includes(f.type)||f.size>24000000)throw Error('Choose a JPG, PNG or WebP under 24 MB.')
  photo=await createImageBitmap(f)
  const back=document.createElement('canvas');back.width=c.width;back.height=c.height
  const under=back.getContext('2d');under.fillStyle='#fff8dc';under.fillRect(0,0,c.width,c.height);cover(under);back.toBlob(b=>{if(c.style.backgroundImage)URL.revokeObjectURL(c.dataset.back);c.dataset.back=URL.createObjectURL(b);c.style.backgroundImage='url('+c.dataset.back+')'},'image/jpeg',.8)
 })
 function cover(ctx){
  const s=Math.max(c.width/photo.width,c.height/photo.height),w=photo.width*s,h=photo.height*s
  ctx.drawImage(photo,(c.width-w)/2,(c.height-h)/2,w,h)
 }
 function image(){
  const out=document.createElement('canvas')
  out.width=c.width;out.height=c.height
  const ctx=out.getContext('2d');ctx.fillStyle='#fff8dc';ctx.fillRect(0,0,out.width,out.height)
  if(photo)cover(ctx)
  ctx.drawImage(c,0,0)
  return out
 }
 handle(tools,async a=>{
  if(a==='photo')return file.click()
  commit()
  if(a==='pen'||a==='erase'){
   erasing=a==='erase'
   $('[data-act=pen]',tools).classList.toggle('chosen',!erasing)
   $('[data-act=erase]',tools).classList.toggle('chosen',erasing)
  }
  if(a==='reset'){keep(snapshot());g.clearRect(0,0,c.width,c.height);photo=null;c.style.backgroundImage=''}
  if(a==='undo'&&undo.length)g.putImageData(undo.pop(),0,0)
  if(a==='stick')modal('Place Whity',stickerGrid(),async(_,s,b)=>{
   const img=$('img',b);await img.decode()
   placed={img,x:c.width/2,y:c.height/2,before:snapshot()};adjust.hidden=false;sheet.close();render();note('Drag Whity, change size or rotate, then choose Place.')
  })
  if(a==='save'){const link=document.createElement('a');link.download='Meyouww.png';link.href=image().toDataURL();link.click()}
  if(a==='send'){
   if(!undo.length&&!photo)throw Error('Draw something or add a photo first.')
   await send(image(),!!photo)
  }
 })
}
const screens={home:'Home screen',lock:'Lock screen',both:'Home and lock screen'}
const states={sent:'On its way',scheduled:'Scheduled',held:'Waiting for quiet hours to end',applied:'On their phone',declined:'Not now',expired:'Expired',cancelled:'Cancelled',failed:'Couldn’t be applied'}
const arrived={sent:'Waiting for your phone',delivered:'On your phone',awaiting_approval:'Open your phone to answer',scheduled:'Scheduled',held:'After quiet hours',applied:'On your phone',declined:'You said not now',expired:'Expired',cancelled:'Cancelled',failed:'Couldn’t be applied'}
const pictureBlob=c=>new Promise(ok=>c.toBlob(b=>b?.type==='image/webp'?ok(b):c.toBlob(ok,'image/png'),'image/webp',.92))
export async function studio({friends,alive,refresh,recipient}){
 page.innerHTML=title('Create','Send a wallpaper to a friend. The Android app puts it on their phone.')+
 '<div class="drawpad"><canvas aria-label="Drawing paper"></canvas><div class="controls"></div></div>'+
 '<section class="deliveries"><h2>Wallpapers</h2>'+'<p class="empty">'+waiting('Checking deliveries…')+'</p>'+'</section>'
 paint($('canvas',page),$('.controls',page),(c,photo)=>{
  modal('Send a wallpaper',friends.length?'<form><label>Friend<select name="friend">'+friends.map(p=>opt(p.id,p.display_name+' · @'+p.username,p.id===recipient)).join('')+'</select></label><label>Screen<select name="screen"><option value="lock">Lock screen</option><option value="home">Home screen</option><option value="both">Both</option></select></label>'+
   '<label>When<select name="when"><option value="">Now</option><option value="later">At a time</option></select></label><label data-later hidden>Their local time<input type="datetime-local" name="at"></label>'+
   '<p>It’s applied on your friend’s phone by the Android app. Their permissions and quiet hours apply. Wallpapers are stored privately until delivery and aren’t end-to-end encrypted.</p><button class="primary">Send wallpaper</button></form>':'<p>Add a friend first.</p>',null,async data=>{
   const at=data.get('when')?data.get('at'):null
   if(data.get('when')&&!at)throw Error('Pick a time.')
   const blob=await pictureBlob(c)
   if(blob.size>5242880)throw Error('This picture is too detailed to send. Try a smaller photo.')
   const path=me.id+'/'+crypto.randomUUID()+(blob.type==='image/webp'?'.webp':'.png')
   const digest=hex(await crypto.subtle.digest('SHA-256',await blob.arrayBuffer()))
   await api('storage/v1/object/wallpapers/'+path,blob)
   const drop=()=>api('storage/v1/object/wallpapers',{prefixes:[path]},'DELETE').catch(()=>{})
   let r
   try{r=await run('create_wallpaper_command',{p_recipient:data.get('friend'),p_target:data.get('screen'),p_path:path,p_mime:blob.type,p_width:c.width,p_height:c.height,p_bytes:blob.size,p_sha256:digest,p_is_doodle:!photo,p_apply_local:at||null})}catch(e){
    if(!e.status||e.status<500)await drop()
    if(e.message==='unavailable')throw Error('This friend isn’t accepting that wallpaper right now.')
    if(e.message==='invalid'&&at)throw Error('Pick a time in the next 7 days, in your friend’s time zone.')
    throw e
   }
   earn('doodle')
   if(r.command_id)await saveWallpaper(me.id,r.command_id,c).catch(()=>{})
   sheet.close()
   note(r.status==='scheduled'?'Scheduled for '+when(r.apply_at):r.status==='held'?'It will arrive after quiet hours.':r.mode==='ask'?'Sent. Your friend will be asked first.':'Sent to your friend’s phone.')
   deliveries()
  })
  const pick=$('[name=when]',sheet)
  if(pick)pick.onchange=()=>$('[data-later]',sheet).hidden=!pick.value
 })
 async function deliveries(){
  const [sent,received]=await Promise.all([rpc('list_sent_wallpapers',{p_limit:12}),rpc('list_received_wallpapers',{p_limit:12})])
  if(!alive())return
  const box=$('.deliveries',page)
  const rows=[...sent.map(w=>({...w,who:w.recipient,out:true})),...received.map(w=>({...w,who:w.sender}))].sort((a,b)=>Date.parse(b.created_at)-Date.parse(a.created_at)).slice(0,14)
  box.innerHTML='<h2>Wallpapers</h2>'+(rows.map(w=>'<div class="item">'+face(w.who)+'<div class="grow">'+esc((w.out?'To ':'From ')+w.who.display_name)+'<small>'+esc((screens[w.target]||'')+' · '+when(w.status==='scheduled'&&w.apply_at?w.apply_at:w.created_at))+'</small></div><strong>'+esc((w.out?states:arrived)[w.status]||w.status)+'</strong>'+
   (w.out&&['sent','scheduled'].includes(w.status)?ib('cancel:'+w.id,'trash','Take back this wallpaper'):'')+'</div>').join('')||empty('Wallpapers you send and receive appear here.'))
  handle(box,async(_,id)=>{if(confirm('Take back this wallpaper?')){await run('cancel_wallpaper_command',{p_id:id}).catch(()=>note('It already arrived.'));await deliveries()}})
 }
 deliveries().catch(()=>{if(alive())$('.deliveries .empty',page).textContent='Couldn’t load deliveries.'})
}
