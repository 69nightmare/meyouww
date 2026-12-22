// Chat drawings, placed the way the Android app places them (feature/chat ChatArtLayer).
// Points are thousandths of a phone-wide page. A mark hangs from a message row, so it keeps
// its place over that message on a phone and here, whatever the size of the window.
export const PHONE=400,EDGE=14,MAX_MARKS=24,MAX_POINTS=192
const uuid=/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i
const between=(n,a,b)=>Number.isInteger(n)&&n>=a&&n<=b
export const clamp=(n,a,b)=>Math.min(b,Math.max(a,Math.round(n)))
// The same limits as ChatArt.valid(): anything else is refused on the phone too.
export function validMark(m){
 return !!m&&Array.isArray(m.points)&&m.points.length>0&&m.points.length<=MAX_POINTS&&m.points.every(p=>p&&between(p.x,0,1000)&&between(p.y,0,1000))&&
  (m.anchor==null||typeof m.anchor==='string'&&m.anchor.length>0&&m.anchor.length<=80)&&
  between(m.offset??0,-10000,10000)&&between(m.width??3,1,12)&&between(m.rotation??0,0,359)&&between(m.stickerSize??60,24,240)&&
  (m.rowY==null||between(m.rowY,-100000,100000))&&(m.aspect==null||between(m.aspect,1,20000))&&
  (m.sticker==null||!m.eraser&&m.points.length===1&&/^whity:[A-Za-z0-9_]{1,56}$/.test(m.sticker))
}
// Drawings saved by the first web version used bare message IDs and a picture of a fixed size.
export const anchored=d=>Array.isArray(d?.marks)&&d.marks.length>0&&d.marks.length<=MAX_MARKS&&d.marks.every(validMark)&&!d.marks.some(m=>uuid.test(m.anchor||''))
/** Where a point falls. row: {top,height}, page: {left,width,height}. */
export function place(m,p,row,page){
 const first=m.points[0],x=page.left+p.x*page.width/1000
 if(m.rowY!=null&&m.aspect!=null)return [x,row.top+m.rowY*row.height/1000+(p.y-first.y)*page.width*m.aspect/1e6]
 return [x,row.top+((m.offset||0)+p.y-first.y)*page.height/1000]
}
/** Hang a finished mark from the nearest row, as ChatArt.anchored() does. rows: [{key,top,height}] */
export function hang(m,rows,page){
 const y=m.points[0].y*page.height/1000
 const away=r=>Math.max(r.top-y,y-r.top-r.height,0)
 const row=rows.length?rows.reduce((a,b)=>away(b)<away(a)?b:a):{key:'e2ee',top:0,height:40}
 return {...m,anchor:row.key,offset:clamp((y-row.top)*1000/page.height,-10000,10000),
  rowY:clamp((y-row.top)*1000/Math.max(1,row.height),-100000,100000),aspect:clamp(page.height*1000/page.width,1,20000)}
}
/** Split a long stroke at the limit a phone accepts. Neighbours share a point so the line stays whole. */
export function segments(m){
 if(m.points.length<=MAX_POINTS)return [m]
 const out=[]
 for(let i=0;i<m.points.length-1;i+=MAX_POINTS-1)out.push({...m,points:m.points.slice(i,i+MAX_POINTS)})
 return out
}
/** At most 24 marks travel in one message. */
export function packets(marks){
 let all=marks.flatMap(segments)
 if(all.length>MAX_MARKS)all=marks.map(m=>m.points.length<=MAX_POINTS?m:{...m,points:Array.from({length:MAX_POINTS},(_,i)=>m.points[Math.round(i*(m.points.length-1)/(MAX_POINTS-1))])})
 return Array.from({length:Math.ceil(all.length/MAX_MARKS)},(_,i)=>all.slice(i*MAX_MARKS,(i+1)*MAX_MARKS))
}
// A wide window has more room beside the messages than a phone. Up to NEAR pixels from the message's own side a mark
// keeps its exact distance on both. Further out it is squeezed into what a phone has left, and `wide` remembers where
// it really was: s side, c distance of its middle from that side, m that middle on the phone page, w the width its
// thousandths stand for, of the width of the chat it was made in. Phones ignore the field.
export const NEAR=300
const squeeze=(c,W)=>c<=NEAR?c:NEAR+(c-NEAR)*(PHONE-NEAR)/(W-NEAR)
const stretch=(c,of,W)=>c<=NEAR?c:NEAR+(c-NEAR)*(W-NEAR)/(of-NEAR)
export const validWide=w=>!!w&&(w.s==='l'||w.s==='r')&&between(w.c,-500,20000)&&between(w.m,-1000,2000)&&between(w.w,PHONE,20000)&&between(w.of,PHONE+1,20000)
/** Where a point falls across a chat W wide, from its left edge. */
export function across(w,x,W){
 const c=stretch(w.c,w.of,W)
 return (w.s==='r'?W-c:c)+(x-w.m)*w.w/1000
}
/** Turns marks made on a wide chat into marks for a phone page. places: [{xs,top,bottom,mine}] in pixels, one per mark. */
export function forPhone(marks,places,W,height){
 // Things that touch belong together, so a face made of five strokes stays a face.
 const boxes=places.map((p,i)=>{const r=marks[i].sticker?(marks[i].stickerSize||60)/2:10;return {l:Math.min(...p.xs)-r,r:Math.max(...p.xs)+r,t:p.top-r,b:p.bottom+r,mine:p.mine}})
 const group=boxes.map((_,i)=>i),root=i=>group[i]===i?i:root(group[i])
 for(let i=0;i<boxes.length;i++)for(let j=0;j<i;j++){
  const a=boxes[i],b=boxes[j]
  if(a.l<=b.r&&b.l<=a.r&&a.t<=b.b&&b.t<=a.b)group[root(i)]=root(j)
 }
 const frames=new Map()
 for(let i=0;i<boxes.length;i++){
  const k=root(i),b=boxes[i],f=frames.get(k)||{l:Infinity,r:-Infinity,mine:0}
  frames.set(k,{l:Math.min(f.l,b.l),r:Math.max(f.r,b.r),mine:f.mine+(b.mine?1:-1)})
 }
 return marks.map((m,i)=>{
  const f=frames.get(root(i)),right=f.mine>0,size=f.r-f.l,middle=(f.l+f.r)/2,c=right?W-middle:middle
  const w=Math.max(PHONE,size),half=Math.min(PHONE,size)/2,k=PHONE/w
  // Kept whole inside the phone page wherever it fits.
  const spot=Math.min(PHONE-half,Math.max(half,squeeze(c,W))),on=right?PHONE-spot:spot
  const points=m.points.map((p,j)=>({x:clamp((on+(places[i].xs[j]-middle)*k)*1000/PHONE,0,1000),y:p.y}))
  return {...m,points,aspect:clamp(height*1000/PHONE,1,20000),wide:{s:right?'r':'l',c:Math.round(c),m:Math.round(on*1000/PHONE),w:Math.round(w),of:Math.round(W)}}
 })
}
