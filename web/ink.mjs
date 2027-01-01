// The drawing sheet over a chat. Where marks go is decided in marks.mjs.
import {$,btn,icon,modal,handle,note,sheet,stickerGrid,whity,ib} from './ui.mjs'
import {PHONE,EDGE,clamp,place,hang,segments,packets,across,validWide,forPhone} from './marks.mjs'
import {pictureOf,phoneName} from './whity.mjs'
const pictures=new Map()
function picture(name,done){
 let p=pictures.get(name)
 if(!p){
  const box=document.createElement('div');box.innerHTML=whity(name)
  p={img:$('img',box),wait:new Set()};p.img.loading='eager'
  pictures.set(name,p)
  // A picture that can't load now is tried again a little later, not on every repaint.
  p.img.decode().then(()=>{p.ready=true},()=>setTimeout(()=>{pictures.delete(name);done()},8000)).finally(()=>{for(const f of p.wait)f();p.wait.clear()})
 }
 if(!p.ready)p.wait.add(done)
 return p.ready?p.img:null
}
const inkColor=c=>'#'+((c??0xffbe326c)&0xffffff).toString(16).padStart(6,'0')

/** One see-through sheet over the timeline. It redraws as the chat scrolls, like the phone's. */
export function inkSheet(timeline){
 const canvas=document.createElement('canvas');canvas.className='ink';canvas.setAttribute('aria-hidden','true')
 timeline.after(canvas)
 const g=canvas.getContext('2d')
 let drawings=[],draft=null,queued=0
 const narrow=()=>timeline.clientWidth<=PHONE+60
 // On a wide window a drawing keeps its phone width and stays on its message's side.
 function pageFor(side){
  const height=timeline.clientHeight,line=$('.line',timeline)
  if(narrow())return {left:0,width:timeline.clientWidth,height}
  const box=timeline.getBoundingClientRect(),style=getComputedStyle(timeline)
  const at=line?.getBoundingClientRect(),left=at?at.left-box.left:parseFloat(style.paddingLeft),right=at?at.right-box.left:timeline.clientWidth-parseFloat(style.paddingRight)
  return {left:side==='right'?right+EDGE-PHONE:left-EDGE,width:PHONE,height}
 }
 /** Everything there is to draw on: a phone's page, or on a wide window the whole width of the messages. */
 function full(){
  if(narrow())return pageFor('left')
  const left=pageFor('left').left,right=pageFor('right');return {left,width:right.left+PHONE-left,height:right.height}
 }
 function rowOf(line,box){
  const bubble=$('.bubble',line)||line,r=bubble.getBoundingClientRect(),gap=line.classList.contains('follow')?4:12
  return {key:line.dataset.key,mine:bubble.classList.contains('mine'),top:r.top-box.top-gap,height:r.height+gap}
 }
 function rows(){
  const box=timeline.getBoundingClientRect()
  return new Map([...timeline.querySelectorAll('.line[data-key]')].map(l=>[l.dataset.key,rowOf(l,box)]))
 }
 function start(){
  const first=timeline.firstElementChild,box=timeline.getBoundingClientRect()
  return {key:'e2ee',top:(first?first.getBoundingClientRect().top-box.top:0)-46,height:40}
 }
 const find=(all,key)=>key==null||key==='e2ee'?start():all.get(key)
 function sideOf(d,all){
  if(d.side)return d.side
  let mine=0
  for(const m of d.marks)mine+=find(all,m.anchor)?.mine?1:-1
  return mine>0?'right':'left'
 }
 function paint(){
  queued=0
  if(!canvas.isConnected)return
  const w=timeline.clientWidth,h=timeline.clientHeight,scale=Math.min(devicePixelRatio||1,3)
  canvas.style.cssText='left:'+timeline.offsetLeft+'px;top:'+timeline.offsetTop+'px;width:'+w+'px;height:'+h+'px'
  if(canvas.width!==Math.round(w*scale)||canvas.height!==Math.round(h*scale)){canvas.width=Math.round(w*scale);canvas.height=Math.round(h*scale)}
  g.setTransform(scale,0,0,scale,0,0);g.clearRect(0,0,w,h)
  const list=draft?[...drawings,draft]:drawings
  if(!list.length)return
  const all=rows(),stamps=[],slim=narrow(),whole=full()
  g.lineCap=g.lineJoin='round'
  for(const d of list){
   const page=d.whole?whole:pageFor(sideOf(d,all))
   for(const m of d.marks){
    const row=m.free?{top:0,height:page.height}:find(all,m.anchor)
    if(!row)continue
    const roomy=!d.whole&&!slim&&validWide(m.wide)
    const spot=p=>{
     if(m.free)return [page.left+p.x*page.width/1000,p.y*page.height/1000]
     const at=place(m,p,row,page);return roomy?[whole.left+across(m.wide,p.x,whole.width),at[1]]:at
    }
    if(m.sticker){stamps.push([m,spot(m.points[0]),page]);continue}
    g.globalCompositeOperation=m.eraser?'destination-out':'source-over'
    g.lineWidth=(m.width??3)*(m.eraser?3:1);g.strokeStyle=inkColor(m.color)
    g.beginPath()
    m.points.forEach((p,i)=>{const [x,y]=spot(p);if(!i){g.moveTo(x,y);g.lineTo(x+.01,y)}else g.lineTo(x,y)})
    g.stroke()
   }
  }
  g.globalCompositeOperation='source-over'
  for(const [m,[x,y]] of stamps){
   // Newer phones may know stickers this page doesn't. Leave those out rather than show another one.
   const file=pictureOf(m.sticker);if(!file)continue
   const img=picture(file,redraw),size=m.stickerSize??60
   if(!img)continue
   const fit=Math.min(size/img.naturalWidth,size/img.naturalHeight),iw=img.naturalWidth*fit,ih=img.naturalHeight*fit
   g.save();g.translate(x,y);g.rotate((m.rotation||0)*Math.PI/180);g.drawImage(img,-iw/2,-ih/2,iw,ih);g.restore()
  }
 }
 function redraw(){if(!queued)queued=requestAnimationFrame(paint)}
 const watch=new ResizeObserver(redraw)
 watch.observe(timeline)
 timeline.addEventListener('scroll',redraw,{passive:true})
 timeline.addEventListener('load',redraw,true)
 document.fonts?.ready.then(redraw)
 return {canvas,redraw,rows,full,narrow,start,
  show(list){drawings=list;for(const l of timeline.children)watch.observe(l);redraw()},
  draft(d){draft=d;redraw()},
  dispose(){watch.disconnect();cancelAnimationFrame(queued);canvas.remove()}}
}

/** A sticker dropped at a point of the window, hung from the message there. */
export function stickerAt(ink,name,clientX,clientY,size=90){
 const box=ink.canvas.getBoundingClientRect(),p=ink.full(),x=clientX-box.left,y=clientY-box.top
 return hang({points:[{x:Math.min(1000,Math.max(0,(x-p.left)*1000/p.width)),y:clamp(y*1000/p.height,0,1000)}],sticker:name,stickerSize:size,rotation:0},[...ink.rows().values()],p)
}
/** Draw over the chat. send(marks, side) gets one packet at a time, in a form a phone can show. */
export function sketch(ink,timeline,tools,send,exit){
 const {canvas}=ink,frame=document.createElement('div')
 frame.className='ink-frame';canvas.after(frame)
 canvas.classList.add('drawing')
 let marks=[],undo=[],current=null,mode='pen',held=-1,grip
 const page=()=>ink.full()
 function show(){
  const p=page()
  frame.style.cssText='left:'+(timeline.offsetLeft+p.left)+'px;top:'+timeline.offsetTop+'px;width:'+p.width+'px;height:'+p.height+'px'
  ink.draft({whole:true,marks:current?[...marks,current]:marks})
  const chosen=marks[held]
  adjust.hidden=!chosen
  if(chosen){size.value=chosen.stickerSize;angle.value=chosen.rotation>180?chosen.rotation-360:chosen.rotation}
 }
 const keep=()=>{undo.push(marks.slice());if(undo.length>30)undo.shift()}
 // One slim bar with the colours, and above the chat the ways out. Two fingers move the chat underneath.
 const inks=['#ff6f9c','#ffffff','#ffc72c','#4fc38a','#5aa9ff'];let ink1=inks[0]
 tools.className='brushes slim'
 tools.innerHTML='<div class="draw-top">'+ib('exit','close','Leave without sending')+'<span class="grow"></span>'+ib('undo','undo','Undo. Hold to clear everything')+btn('send','Send','primary')+'</div>'+
  '<label class="nib"><input type="range" min="1" max="12" value="4" aria-label="Pen width"></label>'+
  '<div class="adjust row" hidden><input aria-label="Sticker size" type="range" min="24" max="240"><input aria-label="Rotate sticker" type="range" min="-180" max="180"></div>'+
  '<div class="inks">'+inks.map((c,i)=>'<button type="button" class="ink-dot" data-act="colour:'+i+'" style="--c:'+c+'" aria-label="'+['Pink','White','Yellow','Green','Blue'][i]+'" aria-pressed="'+!i+'"></button>').join('')+
  '<label class="ink-dot any" title="Any colour"><input type="color" value="#a06bff" aria-label="Any colour"></label><span class="bar"></span>'+ib('erase','eraser','Eraser')+ib('stick','sticker','Stickers')+'</div>'
 const marked=()=>{for(const b of tools.querySelectorAll('[data-act^=colour]'))b.setAttribute('aria-pressed',String(mode==='pen'&&inks[b.dataset.act.split(':')[1]]===ink1))
  $('.any',tools).classList.toggle('chosen',mode==='pen'&&!inks.includes(ink1));$('[data-act=erase]',tools).setAttribute('aria-pressed',String(mode==='erase'))}
 const color=$('[type=color]',tools),width=$('[type=range]',tools),adjust=$('.adjust',tools),[size,angle]=adjust.querySelectorAll('input')
 color.oninput=()=>{ink1=color.value;mode='pen';marked()}
 let waitClear=0
 const undoer=$('[data-act=undo]',tools)
 undoer.onpointerdown=()=>{waitClear=setTimeout(()=>{waitClear=-1;if(marks.length){keep();marks=[];held=-1;show();navigator.vibrate?.(18)}},520)}
 undoer.onpointerup=undoer.onpointerleave=()=>{if(waitClear>0)clearTimeout(waitClear)}
 undoer.oncontextmenu=e=>e.preventDefault()
 size.oninput=angle.oninput=()=>{if(marks[held]){marks[held]={...marks[held],stickerSize:+size.value,rotation:(+angle.value+360)%360};ink.draft({whole:true,marks})}}
 const local=e=>{const r=canvas.getBoundingClientRect();return [e.clientX-r.left,e.clientY-r.top]}
 const point=(x,y)=>{const p=page();return {x:Math.min(1000,Math.max(0,(x-p.left)*1000/p.width)),y:clamp(y*1000/p.height,0,1000)}}
 const spot=m=>{const p=page(),all=ink.rows(),row=m.anchor==='e2ee'?ink.start():all.get(m.anchor);return row?place(m,m.points[0],row,p):null}
 const hung=m=>hang(m,[...ink.rows().values()],page())
 function put(x,y){
  const m=marks[held]
  marks[held]=hung({points:[point(x,y)],sticker:m.sticker,stickerSize:m.stickerSize,rotation:m.rotation})
 }
 const fingers=new Map()
 canvas.onpointerdown=e=>{
  if(e.pointerType==='touch'){fingers.set(e.pointerId,e.clientY);if(fingers.size===2){current=null;grip=null;return show()}}
  if(!e.isPrimary||e.button)return
  const [x,y]=local(e)
  const hit=marks.findLastIndex(m=>{const at=m.sticker&&spot(m),half=(m.stickerSize||60)/2;return at&&Math.abs(at[0]-x)<=half&&Math.abs(at[1]-y)<=half})
  if(hit>=0){keep();held=hit;const at=spot(marks[hit]);grip=[at[0]-x,at[1]-y];canvas.setPointerCapture(e.pointerId);show();return}
  held=-1
  canvas.setPointerCapture(e.pointerId)
  current={points:[point(x,y)],width:+width.value,color:parseInt(ink1.slice(1),16)|0xff000000,eraser:mode==='erase',free:true}
  show()
 }
 canvas.onpointermove=e=>{
  if(fingers.size>1&&fingers.has(e.pointerId)){timeline.scrollTop-=(e.clientY-fingers.get(e.pointerId))/fingers.size;fingers.set(e.pointerId,e.clientY);return show()}
  if(!e.isPrimary)return
  if(grip){const [x,y]=local(e);put(x+grip[0],y+grip[1]);show();return}
  if(!current)return
  for(const s of e.getCoalescedEvents?.()||[e]){
   const next=point(...local(s)),last=current.points.at(-1)
   if(next.x!==last.x||next.y!==last.y)current.points.push(next)
  }
  show()
 }
 canvas.onpointerup=e=>{
  fingers.delete(e.pointerId);grip=null
  if(!current)return show()
  keep()
  const {free,...stroke}=current;current=null
  marks=[...marks,...segments(stroke).map(hung)];show()
 }
 canvas.onpointercancel=e=>{fingers.delete(e.pointerId);grip=null;current=null;show()}
 // The wheel still moves the chat underneath, so a drawing can span more than one screen.
 canvas.onwheel=e=>{e.preventDefault();timeline.scrollTop+=e.deltaMode?e.deltaY*24:e.deltaY}
 const resized=new ResizeObserver(show);resized.observe(timeline)
 function end(){
  resized.disconnect();ink.draft(null);frame.remove();canvas.classList.remove('drawing')
  canvas.onpointerdown=canvas.onpointermove=canvas.onpointerup=canvas.onpointercancel=canvas.onwheel=null
  exit()
 }
 handle(tools,async (a,i)=>{
  if(a==='colour'){ink1=inks[i];mode='pen';return marked()}
  if(a==='erase'){mode=mode==='erase'?'pen':'erase';return marked()}
  if(a==='undo'){if(waitClear===-1){waitClear=0;return}if(undo.length){marks=undo.pop();held=-1;show()}return}
  if(a==='stick')return modal('Place Whity',stickerGrid(),(_,s)=>{
   const p=page()
   keep();marks=[...marks,hung({points:[point(p.left+p.width/2,p.height/2)],sticker:'whity:'+phoneName(s),stickerSize:90,rotation:0})]
   held=marks.length-1;sheet.close();show();note('Drag Whity into place. Use the sliders to resize or turn.')
  },null,'rise')
  if(a==='exit')return end()
  if(a==='send'){
   if(!marks.some(m=>!m.eraser))throw Error('Make a mark or place Whity first.')
   const list=packets(marks),flat=list.flat(),p=page(),all=ink.rows()
   const row=m=>m.anchor==='e2ee'?ink.start():all.get(m.anchor)
   const places=flat.map(m=>{const r=row(m)||{top:0,height:40},at=m.points.map(q=>place(m,q,r,p));return {xs:at.map(a=>a[0]-p.left),top:Math.min(...at.map(a=>a[1])),bottom:Math.max(...at.map(a=>a[1])),mine:!!r.mine}})
   const side=places.filter(x=>x.mine).length*2>=places.length?'right':'left'
   const ready=ink.narrow()?flat.map(m=>({...m,points:m.points.map(q=>({x:Math.round(q.x),y:q.y}))})):forPhone(flat,places,p.width,p.height)
   for(let i=0,at=0;i<list.length;at+=list[i++].length){
    if(!await send(ready.slice(at,at+list[i].length),side)){marks=list.slice(i).flat();return show()}
   }
   end()
  }
 })
 show()
 return {end,
  /** Puts a sticker down where it was dropped, ready to be moved, resized or turned. */
  stick(mark){keep();marks=[...marks,mark];held=marks.length-1;show()}}
}
