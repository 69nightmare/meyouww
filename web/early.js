// Runs before anything is drawn, so the loading screen already has the sky of the hour. sky.mjs takes over from here.
(function(){
 var root=document.documentElement,d=new Date(),m=d.getHours()*60+d.getMinutes(),sky,motion
 try{sky=localStorage.getItem('mw-sky');motion=localStorage.getItem('mw-motion')}catch(e){}
 if(!/^(dawn|day|gold|dusk|night)$/.test(sky||''))sky=m<300?'night':m<480?'dawn':m<960?'day':m<1110?'gold':m<1200?'dusk':'night'
 root.dataset.sky=sky
 if(motion==='calm'||motion==='off')root.dataset.motion=motion
})()
