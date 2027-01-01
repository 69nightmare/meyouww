// Runs before anything is drawn: the page gets the sky of the hour, a signed-in person's files start
// loading at once, and a file that doesn't arrive never leaves someone looking at cards forever.
(function(){
 var root=document.documentElement,d=new Date(),m=d.getHours()*60+d.getMinutes(),sky,motion,signedIn
 try{sky=localStorage.getItem('mw-sky');motion=localStorage.getItem('mw-motion');signedIn=!!localStorage.getItem('mw-web-1')}catch(e){}
 if(!/^(dawn|day|gold|dusk|night)$/.test(sky||''))sky=m<300?'night':m<480?'dawn':m<960?'day':m<1110?'gold':m<1200?'dusk':'night'
 root.dataset.sky=sky
 // Two loading screens take turns at random: Whity's cards, or the name rolling its letters.
 root.dataset.load=Math.random()<.5?'deck':'word'
 // On Christmas Day Whity greets everyone instead. world.mjs gives her three seconds from here.
 if(d.getMonth()===11&&d.getDate()===25){
  root.dataset.load='wish';root.dataset.from=Math.round(performance.now())
  var card=document.createElement('link');card.rel='preload';card.as='image';card.href='assets/load_kusurimas.webp';document.head.appendChild(card)
 }
 if(motion==='calm'||motion==='off')root.dataset.motion=motion
 // Without this each file is only discovered after the one that asks for it. scripts/test_web.mjs keeps the list right.
 if(signedIn)'backup boxes callpolicy calls callstring callview chat contact cycle cycle-log desk diary draw drive hold ink lights together marks media pad pet pet-data pet-rules photos planner presence restore signin link spill stick stickers swipe transfer voice walls care care-data'.split(' ').forEach(function(n){
  var l=document.createElement('link');l.rel='modulepreload';l.href=n+'.mjs';document.head.appendChild(l)
 })
 function say(words,again){
  var s=document.getElementById('splash')
  if(!s||root.dataset.ready)return
  s.dataset.said='1';s.querySelector('.busy span').textContent=words
  if(again&&!s.querySelector('button')){var b=s.appendChild(document.createElement('button'));b.type='button';b.textContent='Try again';b.onclick=function(){location.reload()}}
 }
 addEventListener('error',function(e){
  var t=e.target,url=t&&(t.src||t.href)
  if(!url||!/^(SCRIPT|LINK)$/.test(t.tagName)||t.rel==='modulepreload'||String(url).indexOf(location.origin)!==0||root.dataset.ready)return
  var tried;try{tried=sessionStorage.getItem('mw-retry');sessionStorage.setItem('mw-retry','1')}catch(x){tried='1'}
  // Once by itself, then it is up to the person.
  if(!tried)setTimeout(function(){location.reload()},1200)
  else say('Part of Meyouww didn’t arrive. Check your connection.',true)
 },true)
 setTimeout(function(){say('Still loading. Your connection is slow.')},6000)
 setTimeout(function(){say('This is taking too long. Check your connection.',true)},15000)
})()
