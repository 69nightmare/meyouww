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
