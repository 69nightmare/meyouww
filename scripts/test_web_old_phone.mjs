// The short download page, and the word to someone whose phone still has an old Meyouww. Against fixtures.
import assert from 'node:assert/strict'
import {chromium,devices} from 'playwright'
const shots=process.env.SHOTS,site='http://127.0.0.1:4173',b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),me={id:'00000001-1111-4111-8111-111111111111',display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},errors=[]
const {defaultBrowserType,...pixel}=devices['Pixel 7']
async function open(phones,{android=false,github=true}={}){
 const c=await b.newContext({locale:'en-US',timezoneId:'UTC',...(android?pixel:{viewport:{width:1280,height:840}})}),p=await c.newPage();p.setDefaultTimeout(9000);p.on('pageerror',e=>errors.push(e.message))
 await p.addInitScript(()=>{localStorage['mw-motion']='calm';localStorage['mw-sky']='day'})
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://api.github.com/**',r=>github?r.fulfill({headers:{'Access-Control-Allow-Origin':'*'},json:{tag_name:'v0.45.2',assets:[{name:'meyouww-v0.45.2.apk',size:102348819}]}}):r.fulfill({status:403,json:{message:'rate limit'},headers:{'Access-Control-Allow-Origin':'*'}}))
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  let json=[];if(name==='profiles')json=[me];if(name==='web_timezone')json='UTC';if(name==='web_inbox')json={};if(name==='unread_activity_count')json=0;if(name==='set_presence')json={status:'ok'};if(name==='call_command')json={state:'unavailable',items:[]};if(name==='my_phones')json=phones;if(name==='web_chat')json={ok:true}
  r.fulfill({json,headers}).catch(()=>{})
 })
 await p.goto(site+'/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id);return {p,c}
}
const phone=version=>({id:'x',name:'Xiaomi <b>',version,this:false}),direct='https://github.com/69nightmare/meyouww/releases/download/v0.45.2/meyouww-v0.45.2.apk',always='https://github.com/69nightmare/meyouww/releases/latest/download/meyouww.apk'
try{
 {
  const {p,c}=await open([]);await p.goto(site+'/get.html');await p.waitForSelector('#file:has-text("Download Meyouww 0.45.2")');assert.equal(await p.locator('#file').getAttribute('href'),direct);assert.match(await p.locator('#which').innerText(),/0\.45\.2 · 102 MB/);if(shots)await p.screenshot({path:shots+'/get.png'});await c.close()
  const limited=await open([],{github:false,android:true});await limited.p.goto(site+'/get.html');await limited.p.waitForFunction(u=>document.querySelector('#file').href===u,always);assert.equal(await limited.p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);await limited.c.close()
 }
 {
  // On the old phone itself: straight to the file. On a computer: the short address, or a code to scan.
  const {p,c}=await open([phone('0.45.1'),phone('0.27.2')],{android:true});await p.goto(site);await p.waitForSelector('.old-phone');assert.match(await p.locator('#sheet').innerText(),/Xiaomi <b> still has version 0\.27\.2[^]*latest is 0\.45\.2/);assert.equal(await p.locator('.old-phone a.primary').getAttribute('href'),direct);if(shots)await p.screenshot({path:shots+'/old-phone.png'})
  await p.locator('[data-act=later]').click();await p.waitForSelector('#sheet:not([open])',{state:'attached'});await p.reload();await p.waitForSelector('.old-phone');await c.close()
 }
 {
  const {p,c}=await open([phone('0.15.1')]);await p.goto(site);await p.waitForSelector('.old-phone:has-text("meyouww.vercel.app/get")');await p.locator('[data-act=code]').click();await p.waitForSelector('#getapp canvas');assert.equal(await p.locator('#getapp a.primary').getAttribute('href'),direct);await c.close()
  for(const list of [[],[phone('0.44.0'),phone('0.45.1')],[phone(null)],{message:'no'}]){const x=await open(list);await x.p.goto(site);await x.p.waitForSelector('.morning');await x.p.waitForSelector('#splash',{state:'detached'});await x.p.waitForTimeout(1900);assert.equal(await x.p.locator('.old-phone').count(),0,JSON.stringify(list));await x.c.close()}
 }
 assert.deepEqual(errors,[]);console.log('The download page and the word about an old phone passed')
}finally{await b.close()}
