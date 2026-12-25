// A new browser: the whole chat is there at once with small previews, and the real photos and videos follow from Drive,
// several at a time and newest first. Against fixtures; no account and no real Drive is used.
import assert from 'node:assert/strict'
import {createCipheriv,randomBytes} from 'node:crypto'
import {readFileSync} from 'node:fs'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,site='http://127.0.0.1:4173',b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),id=n=>String(n).padStart(8,'0')+'-1111-4111-8111-111111111111'
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},mira={id:id(2),display_name:'Mira',username:'mira',level:'friend'},jay={id:id(3),display_name:'Jay',username:'jay',level:'friend'}
const key=randomBytes(32),seal=x=>{const iv=randomBytes(12),c=createCipheriv('aes-256-gcm',key,iv);return Buffer.concat([iv,c.update(x),c.final(),c.getAuthTag()])}
const T=Date.parse('2026-12-20T10:00:00Z'),thumb='/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA0JCgsKCA0LCgsODg0PEyAVExISEyccHhcgLikxMC4pLSwzOko+MzZGNywtQFdBRkxOUlNSMj5aYVpQYEpRUk//2wBDAQ4ODhMREyYVFSZPNS01T09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT0//wAARCABAADADASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD06oLm8gttvmsctnAVSxOBnoPap65zWILw60v2VwqOiuwAO8t80eQewAcE/QUDRpJqMkmrfYxEFRS25ick8cf59xVu6uEtYTLLnaCAcCoYLeNJhdy/LcPEFcZzg9/8+1PuVS6t3hOV3DhiMgHtU6o1fI5Ky06/qPtZxc26zKpUNng/XFSGRFdUZ1Dt0Unk1UluIdNtVjPJUBVUdTWFazNd6/bySHLKxOfwPFTKpZpdQVLmvJbF3VdXksNXWINmNox8p9cmri6jBJCbkRjeq4U9euOM/gPyrlvEzNJq1xxymAB7YqK3vUjgkuJWIhjj8xs9vWuV1pKbSOl0IumpHUG4It23E/vATmktrseYqMfvfpXPaFq8erwExs2Mnhuo9Kx/Gr3tq9oIWdE3b9ydScVUZScrGTikrnT61IYppNxJ2DK/U8Cn+H4f9OQnkohY/wAqoaxcT3OjadebMNIqiVSOpxn8B1rb8Lw40/7STkyng4xwKqEffNZTtQ/AyvGVo0Nwt8hwjjax7Bh/9b+Vc3FbzXOh3sUX3pjgBjxwex969I1exTUdNmtZGChhkMegI5BrjbVPJieAKXUMQxjHYHrUVoOM7rqTSqc1PlZU8NQx+HrF5LtgXdsHuc46D1rftZI9asP3yI0sRyAcEYPSuR8VykxWxt2AQNkMT06f0GPxq54BuR5tzHvLeYc89vYVai3G7IbS2OxnP/Eu2nA2/K3H3fQ1qWflrbIkfQDj396xre9hNw+SjiRsc8546CrdnLm6CwFTE2GHPTI5A/Srg7MiSbVh2vNMLMJE4TdncSD+Vcampw6Zbusqs0m4FlUZyST/AEFehyRpIuJFDD3qpNp6tjy2xg5welVOF3cUJpKx5TrDTSNClzbTW9sZTiR1wAp6Z9Pxq1oVjPHqi/2c7eRGhWeTG4KT0C+9egSaN5pYusb7uPm5H5UtvpBtQEtliij7qvAz64pWZrenaxz6eGbN1haG5u4ngYMMTHBP9K39It4bYxQww+XsGMZJ/Wp/7PlByrID35qe0tGhkMkjAtjAxTjF3FKULOx//9k='
const real=readFileSync(new URL('../web/assets/whity_hi.webp',import.meta.url)),messages=[],files=new Map()
function add(n,peer,more){const chat=id(peer+100);messages.push({id:id(1000+messages.length),conversationId:chat,fromMe:n%2===0,senderId:n%2?id(peer):me.id,status:'read',sentAt:T+n*60000,seq:n,deleted:false,reactions:'{}',saved:false,starred:false,...more});return messages.at(-1)}
const file=(mime,local,more={})=>({kind:'file',attachment:JSON.stringify({meta:{path:'x',key:'k',sha256:'s',mime,name:'f',size:9,thumb,...more},local})})
// Mira: 40 photos between words, a video, a voice note, a drawing. Jay: two photos and an older one that is broken in Drive.
for(let i=0;i<40;i++){add(i*2,2,{kind:'text',text:'Line '+i});add(i*2+1,2,file('image/webp','p'+i+'.webp',{width:300,height:400}));files.set('m-p'+i+'.webp',seal(real))}
const film=add(90,2,file('video/mp4','v.mp4',{width:640,height:360,durationMs:12000}));files.set('m-v.mp4',seal(Buffer.alloc(400000,7)))
const words=add(91,2,file('audio/mp4','a.m4a',{thumb:undefined}));files.set('m-a.m4a',seal(Buffer.alloc(3000,5)))
add(92,2,{kind:'chat_art',extra:JSON.stringify({marks:[{points:[{x:200,y:100},{x:600,y:120}],width:4,color:-4312468,anchor:'e2ee',offset:20,rowY:0,aspect:500}]})});add(93,2,{kind:'text',text:'The newest line'})
for(let i=0;i<3;i++){add(i,3,file('image/webp','j'+i+'.webp'));files.set('m-j'+i+'.webp',i===1?Buffer.alloc(900,1):seal(real))}
const manifest=seal(JSON.stringify({v:1,owner:me.id,createdAt:Date.parse('2026-12-21T00:00:00Z'),members:[],conversations:[2,3].map(p=>({id:id(p+100),peerId:id(p),peerName:'x',lastFromMe:true,lastAt:T,unread:0,muted:false})),messages}))
const names=['meyouww-chats-v1',...files.keys()],errors=[],asked=[];let flying=0,most=0,done=0,gate=null,down=false
const context=await b.newContext({viewport:{width:1280,height:860},locale:'en-US',timezoneId:'UTC'})
async function open(){
 const p=await context.newPage();p.setDefaultTimeout(9000);p.on('pageerror',e=>errors.push(e.message))
 await p.addInitScript(()=>{localStorage['mw-motion']='calm';localStorage['mw-sky']='day'})
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:"window.asked=0;window.google={accounts:{id:{initialize(){},renderButton(){}},oauth2:{initTokenClient:o=>({requestAccessToken(){window.asked++;o.callback({scope:o.scope,access_token:'drive'})}})}}}"}))
 await p.route('https://www.googleapis.com/**',async r=>{
  const q=r.request(),url=new URL(q.url()),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  assert.equal(q.headers().authorization,'Bearer drive')
  if(url.pathname.endsWith('/files'))return r.fulfill({headers,json:{files:names.filter(n=>!url.searchParams.get('q')||n===names[0]).map(n=>({id:n.replaceAll('.','_'),name:n,size:String((n===names[0]?manifest:files.get(n)).length),modifiedTime:'2026-12-21T00:00:00Z'}))}})
  const n=names.find(x=>x.replaceAll('.','_')===decodeURIComponent(url.pathname.split('/').pop()));if(n===names[0])return r.fulfill({headers,body:manifest})
  asked.push(n);flying++;most=Math.max(most,flying);if(gate)await gate;await new Promise(ok=>setTimeout(ok,60));flying--
  if(down)return r.abort();done++;return r.fulfill({headers,body:files.get(n)})
 })
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};let json=[]
  if(name==='profiles')json=[me];if(name==='list_friends')json=[mira,jay];if(name==='web_timezone')json='UTC';if(['web_inbox','wallpaper_feedback'].includes(name))json={};if(name==='unread_activity_count')json=0;if(['set_presence','peer_presence'].includes(name))json={status:'ok'};if(name==='call_command')json={state:'unavailable',items:[]}
  if(name==='backup_key')json={status:'ok',key:key.toString('base64')}
  if(name==='web_chat')json=a.op==='read'?{rows:[],removed:[],stamp:'0'}:a.op==='enroll'?{ok:true}:[]
  r.fulfill({json,headers}).catch(()=>{})
 })
 return p
}
const room=p=>'.roomlist [data-act="room:'+p.id+'"]'
try{
 {
  const p=await open();await p.goto(site+'/privacy.html');await p.evaluate(u=>localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}})),me.id)
  let go;gate=new Promise(ok=>{go=ok});await p.goto(site);await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'});await p.waitForFunction(()=>!!window.google?.accounts?.oauth2);await p.waitForTimeout(300)
  const from=Date.now();await p.locator('#rail [data-act=chat]').click();await p.waitForSelector(room(mira)+' small:has-text("The newest line")');await p.locator(room(mira)).click();await p.waitForSelector('.words:text-is("The newest line")')
  // Not one photo has arrived yet, and everything is there: words, the drawing, a preview for each picture and the video.
  assert.equal(done,0);assert.ok(Date.now()-from<4000,'at once');assert.equal(await p.locator('.shot.soft').count(),41);assert.equal(await p.locator('.shot img').count(),41);assert.ok(await p.locator('.words').count()>=41);assert.equal(await p.locator('.soft-note').count(),1)
  assert.match(await p.locator('.shot:has(b)').innerText(),/0:12/);const size=()=>p.evaluate(()=>[...document.querySelectorAll('.shot')].map(e=>Math.round(e.getBoundingClientRect().height)).join()),before=await size();if(shots)await p.screenshot({path:shots+'/media-1.png'})
  go();gate=null;await p.waitForFunction(()=>document.querySelectorAll('button.shot.soft').length===0);assert.ok(most>=5,'several at a time: '+most);assert.equal(await size(),before,'nothing jumps when the real ones come')
  // The newest and the small ones first, the video after them.
  assert.ok(asked.indexOf('m-p39.webp')<8&&asked.indexOf('m-p39.webp')<asked.indexOf('m-p5.webp'),asked.slice(0,8).join());const at=n=>asked.indexOf(n);assert.ok([...Array(40).keys()].every(i=>at('m-p'+i+'.webp')<at('m-v.mp4')),'the video after the photos');assert.ok(at('m-p0.webp')<at('m-j0.webp'),'the open chat before the others');assert.equal(await p.locator('video.shot').count(),1);assert.equal(await p.locator('.bubble audio').count(),1)
  if(shots)await p.screenshot({path:shots+'/media-2.png'});await p.locator('button.shot').last().click();await p.waitForSelector('#sheet .wallbig');await p.keyboard.press('Escape')
  // The broken one kept nobody waiting, and stays a preview.
  await p.locator(room(jay)).click();await p.waitForFunction(()=>document.querySelectorAll('.shot:not(.soft)').length===2&&document.querySelectorAll('.shot.soft').length===1);assert.equal(await p.evaluate(()=>window.asked),1,'Google asked once');await p.close()
 }
 {
  // The next day, without Drive: all of it is still here.
  asked.length=0;const p=await open();await p.goto(site);await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'});await p.locator('#rail [data-act=chat]').click();await p.locator(room(mira)).click();await p.waitForFunction(()=>document.querySelectorAll('.shot').length===41&&!document.querySelector('.shot.soft'));assert.equal(asked.length,0)
  // One that is missing comes with a tap.
  files.set('m-j1.webp',seal(real));await p.locator(room(jay)).click();await p.waitForFunction(()=>document.querySelectorAll('.shot:not(.soft)').length===2&&document.querySelectorAll('.shot.soft').length===1);await p.locator('.shot.soft').click()
  await p.waitForFunction(()=>!document.querySelector('.shot.soft')&&document.querySelectorAll('.shot').length===3);await p.close()
 }
 assert.deepEqual(errors,[]);console.log('A new browser shows the whole chat at once, and its photos and videos follow')
}finally{await b.close()}
