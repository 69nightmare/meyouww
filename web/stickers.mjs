import {$,$$,btn,ib,icon,handle,modal,page,title,whity,packTabs,calm,face,esc} from './ui.mjs'
import {me} from './api.mjs'
import {sets} from './whity.mjs'
let pack=0,index=0
export function collection(ctx){
 const {friends,groups,go}=ctx,names=sets[pack][1]
 const at=n=>names[(index+n)%names.length]
 const cards=()=>[2,1,0].map(n=>'<div class="print p'+n+'">'+whity(at(n),!n)+'</div>').join('')
 page.innerHTML=title('Whity stickers')+
  '<div class="split"><section class="largeDeck"><div class="cardwall" id="swipe"><i class="shine">✦</i><i class="shine">✦</i><i class="shine">✧</i><div class="deck">'+cards()+'</div></div>'+
  '<div class="deckctrl">'+ib('turn:-1','back','Previous sticker')+'<b role="status">'+(index+1)+' / '+names.length+'</b>'+ib('turn:1','next','Next sticker')+'</div>'+
  btn('send','Send in chat '+icon('send'),'primary')+'</section>'+
  '<section><h2>Whity’s collection</h2>'+packTabs(pack,i=>'data-act="pack:'+i+'"')+'<div class="gallery">'+names.map((s,i)=>'<button type="button" data-act="pick:'+i+'" aria-pressed="'+(i===index)+'">'+whity(s)+'</button>').join('')+'</div></section></div>'
 const deck=$('.deck',page),wall=$('#swipe'),thumbs=$$('.gallery button',page)
 function show(next,way){
  const old=$('.p0',deck)?.cloneNode(true)
  thumbs[index].setAttribute('aria-pressed','false')
  index=(next+names.length)%names.length
  thumbs[index].setAttribute('aria-pressed','true')
  deck.innerHTML=cards()
  $('.deckctrl b',page).textContent=index+1+' / '+names.length
  if(calm()||!old)return
  deck.append(old)
  old.animate([{transform:'rotate(-5deg)'},{transform:'translate('+way*-115+'%,-8%) rotate('+way*-26+'deg)',opacity:0}],{duration:330,easing:'cubic-bezier(.25,.7,.3,1)',fill:'forwards'}).finished.then(()=>old.remove(),()=>old.remove())
  $('.p0',deck).animate([{transform:'translate(9%,3%) scale(.9) rotate(10deg)'},{transform:'rotate(-5deg)'}],{duration:485,easing:'cubic-bezier(.15,1.35,.34,1)'})
 }
 const turn=way=>show(index+way,way)
 let from=null,dx=0
 const release=()=>{from=null;deck.style.transform=''}
 wall.onpointerdown=e=>{if(!e.isPrimary)return;from=e.clientX;dx=0;wall.setPointerCapture(e.pointerId)}
 wall.onpointermove=e=>{if(from==null)return;dx=e.clientX-from;if(!calm())deck.style.transform='translateX('+dx*.55+'px) rotate('+dx*.06+'deg)'}
 wall.onpointerup=()=>{if(from==null)return;release();turn(dx>26?-1:1)}
 wall.onpointercancel=release
 handle(page,(a,n)=>{
  if(a==='turn')return turn(+n)
  if(a==='pick')return show(+n,1)
  if(a==='pack'){
   pack=+n;index=0;const top=page.scrollTop,left=$('.packs',page).scrollLeft
   collection(ctx);page.scrollTop=top;$('.packs',page).scrollLeft=left
   return $('.packs [aria-pressed=true]',page).focus({preventScroll:true})
  }
  const sticker=names[index]
  modal('Send to',[...friends,...groups].map(p=>btn('to:'+p.id,face(p)+'<span class="grow"><strong>'+esc(p.display_name)+'</strong></span>'+icon('send'),'contact')).join('')+
   btn('to:'+me.id,'<span class="avatar notes" data-tone="butter">'+icon('draw')+'</span><span class="grow"><strong>My notes</strong></span>'+icon('send'),'contact'),
   (op,id)=>go('chat',id,{sticker}))
 })
 const keys=e=>{
  if(!wall.isConnected)return removeEventListener('keydown',keys)
  if(['ArrowLeft','ArrowRight'].includes(e.key)&&!$('dialog[open]')&&!e.target.matches('input,textarea,select'))turn(e.key==='ArrowLeft'?-1:1)
 }
 addEventListener('keydown',keys)
}
