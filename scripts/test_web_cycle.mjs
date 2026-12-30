// The cycle diary against fixtures: writing a page, what comes of it, goals, pregnancy, the report, and what a partner sees.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),id=n=>String(n).padStart(8,'0')+'-1111-4111-8111-111111111111',now=new Date('2027-01-15T12:00:00Z')
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},mira={id:id(2),display_name:'Mira',username:'mira',level:'partner'}
const k=n=>new Date(+now+n*864e5).toISOString().slice(0,10),run=(from,n)=>Array.from({length:n},(_,i)=>k(from+i)),errors=[],calls=[]
const starts=[-152,-124,-95,-68,-39,-11];let days=starts.flatMap(s=>run(s,5)),goal='track',since=null,shared=[],ready=true
let logs=[...starts.flatMap(s=>[{day:k(s),flow:'heavy',symptoms:['cramps','tired']},{day:k(s-2),feelings:['irritable'],symptoms:['bloating']},{day:k(s+11),feelings:['happy']}]),...Array.from({length:20},(_,i)=>({day:k(-32+i),temperature:+(36.4+(i>8&&i<20?.3:0)+i%3*.02).toFixed(2),weight:56+i%4*.1}))]
logs=[...new Map(logs.map(l=>[l.day,{...logs.filter(x=>x.day===l.day).reduce((a,x)=>({...a,...x}),{})}])).values()].filter(l=>l.day<k(0)).sort((x,y)=>x.day<y.day?-1:1)
async function open({width=1280,height=900,sky='day'}={}){
 const c=await b.newContext({viewport:{width,height},locale:'en-US',timezoneId:'UTC'}),p=await c.newPage();p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message));p.on('dialog',d=>d.accept())
 await p.clock.setFixedTime(now);await p.addInitScript(s=>{localStorage['mw-motion']='calm';localStorage['mw-sky']=s;window.print=()=>{window.printed=document.querySelector('#report').innerText}},sky)
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};calls.push([name,a]);let json=[]
  if(name==='profiles')json=[me];if(name==='list_friends')json=[mira];if(name==='web_timezone')json='UTC';if(name==='web_inbox')json={};if(name==='unread_activity_count')json=0;if(name==='set_presence')json={status:'ok'};if(name==='call_command')json={state:'unavailable',items:[]}
  if(name==='cycle_get')json=a.p_owner?shared[0]:{mine:true,cycle_days:30,period_days:5,days:days.map(day=>({day}))}
  if(name==='cycle_shared_with_me')json=shared
  if(name==='cycle_diary')json=ready?{goal,since,logs}:{message:'no such function'}
  if(name==='cycle_write'){logs=logs.filter(l=>l.day!==a.p_day);if(Object.keys(a.p_data).length)logs.push({day:a.p_day,...a.p_data});if(['light','medium','heavy'].includes(a.p_data.flow)&&!days.includes(a.p_day))days=[...days,a.p_day];json={status:'ok'}}
  if(name==='cycle_goal'){goal=a.p_goal;since=a.p_since;json={status:'ok'}}
  r.fulfill({status:name==='cycle_diary'&&!ready?404:200,json,headers}).catch(()=>{})
 })
 await p.goto('http://127.0.0.1:4173/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 await p.goto('http://127.0.0.1:4173/');await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'});await p.evaluate(()=>document.querySelector('#rail [data-act=cycle]').click())
 return {p,c,last:n=>calls.findLast(x=>x[0]===n)?.[1]}
}
try{
 {
  // Whity on a period day: kind words, treats and tips, only here. Elsewhere she never says why.
  const usual=days;days=[...days,k(-1),k(0)]
  const {p,c}=await open();await p.waitForSelector('.care .jarful'),await p.waitForFunction(()=>document.querySelectorAll('.care .jarful img').length===3)
  assert.match(await p.locator('.care').innerText(),/Whity shares her treats\s+Day 2/)
  const words=()=>p.locator('.care .words').innerText(),tip=()=>p.locator('.care .tip p').innerText(),left=()=>p.locator('.care .jarful img').count(),first=await words(),advice=await tip();assert.ok(first.length>10&&advice.length>10)
  if(shots)await p.locator('.care').screenshot({path:shots+'/carew-1.png'})
  // Her own treats, out of the same jar as in her corner: three a day.
  const take=()=>p.getByRole('button',{name:'Take a treat'}).click();await take();const second=await words();assert.notEqual(second,first);assert.notEqual(await tip(),advice,'a tip comes with it');assert.equal(await left(),2);await p.waitForSelector('.care .brought[src*=treat_]')
  await take();assert.notEqual(await words(),second,'not the same words twice');const store=()=>p.evaluate(()=>JSON.parse(localStorage[Object.keys(localStorage).find(k=>k.startsWith('mw-pet:'))]))
  assert.equal((await store()).treats,1);assert.equal((await store()).totalTreats,0,'she gave them away, she didn’t eat them')
  if(shots){await p.waitForTimeout(700);await p.locator('.care').screenshot({path:shots+'/carew-2.png'})}
  await take();assert.equal(await left(),0);assert.match(await p.locator('.care .offer').innerText(),/jar is empty/);assert.ok(await p.getByRole('button',{name:'Take a treat'}).isDisabled())
  const now3=await tip();await p.getByRole('button',{name:'Another tip'}).click();assert.notEqual(await tip(),now3,'tips are free')
  // Elsewhere she is only sweeter, and nothing about these days stays in the browser.
  await p.evaluate(()=>document.querySelector('#rail [data-act=home]').click());await p.waitForSelector('.morning')
  const said=new Set();for(let i=0;i<8;i++){await p.clock.setFixedTime(new Date(+now+(i+1)*36e5));await p.evaluate(()=>{document.querySelector('.stage .say').hidden=true;document.querySelector('.stage .pet').click()});await p.waitForTimeout(60);said.add(await p.locator('.stage .say').innerText())}
  await p.clock.setFixedTime(now)
  const {sweet}=await import('../web/care-data.mjs');assert.ok([...said].some(s=>sweet.includes(s)),'she is sweeter today: '+[...said].join(' | '));assert.ok(![...said].some(s=>/period|cramp|cycle/i.test(s)),'and never says why')
  assert.ok(!await p.evaluate(()=>Object.entries(localStorage).some(([k,v])=>/care/.test(k)||/period|cramp/i.test(v))),'no trace of it is kept')
  await p.evaluate(()=>document.querySelector('#rail [data-act=cycle]').click());await p.waitForSelector('.care');assert.equal(await left(),0)
  await p.locator('[name=care]').evaluate(e=>e.click());assert.equal(await p.locator('.care').count(),0,'she can be asked not to')
  await p.locator('[name=care]').evaluate(e=>e.click());await p.waitForSelector('.care')
  await c.close()
  const small=await open({width:360,height:760,sky:'night'});await small.p.waitForSelector('.care .jarful');assert.equal(await small.p.evaluate(()=>document.documentElement.scrollWidth),360);const slots=await small.p.locator('.care .jarful i').evaluateAll(all=>new Set(all.map(e=>e.offsetTop)).size);assert.equal(slots,1,'the jar in one row');if(shots)await small.p.locator('.care').screenshot({path:shots+'/carew-3.png'});await small.c.close()
  // Marked just now: the calendar stays where it is, and she comes below it.
  days=usual;const late=await open();await late.p.waitForSelector('.toc-stack');assert.equal(await late.p.locator('.care').count(),0)
  const pad=()=>late.p.locator('.toc-stack').boundingBox().then(r=>r.y);await late.p.locator('.toc-stack').scrollIntoViewIfNeeded();const at=await pad();days=[...usual,k(0)]
  await late.p.locator('[data-act=begin]').evaluate(e=>e.click());await late.p.waitForSelector('.x-care-later .care');assert.equal(await pad(),at);await late.c.close()
  days=usual;console.log('Whity’s care on period days passed')
 }
 {
  const {p,c,last}=await open();await p.waitForSelector('.days7 .now');assert.equal(await p.locator('.care').count(),0,'only on period days')
  assert.equal(await p.locator('.days7 button').count(),7);assert.equal(await p.locator('.days7 button:disabled').count(),3,'days to come can’t be written')
  assert.match(await p.locator('.petals').innerText(),/give or take a day/);assert.match(await p.locator('.cycles').innerText(),/Regular: between 27 and 29 days/)
  const feels=await p.locator('.mini[data-tone=butter]').innerText();assert.match(feels,/Happy/);assert.match(await p.locator('.mini[data-tone=lilac]').innerText(),/High[^]*Never use it as birth control/i)
  assert.equal(await p.locator('.patterns tbody tr').count(),5);assert.ok(await p.locator('.patterns tr:has-text("Cramps") [data-part=period]').innerText()>=5)
  assert.ok(await p.locator('.chart polyline').count());await p.locator('[data-act="chart:weight"]').click();await p.waitForSelector('[data-act="chart:weight"][aria-pressed=true]')
  if(shots)await p.locator('#page').evaluate(async(e)=>{e.scrollTop=0}),await p.screenshot({path:shots+'/cyw-1.png'})
  // A page: what can't be true together isn't, numbers step from the last ones, and it is kept whole.
  await p.locator('.x-today [data-act^=page]').click();await p.waitForSelector('.diary');const tap=(f,w)=>p.locator('[data-field='+f+'] [data-word='+w+']').click()
  await tap('flow','light');await tap('flow','heavy');await tap('symptoms','cramps');await tap('symptoms','fine');await tap('symptoms','tired');await tap('sex','protected');await tap('sex','none');await tap('sex','high_drive');await tap('ovulation','positive')
  await p.locator('[aria-label="More: Weight (kg)"]').click();await p.locator('[aria-label="More: Weight (kg)"]').click();await p.locator('[aria-label="More: Glasses of water"]').click();await p.locator('[name=temperature]').fill('36.62');await p.locator('[name=note]').fill('  Slept <b>well</b> ')
  if(shots)await p.screenshot({path:shots+'/cyw-2.png'})
  const weight=logs.findLast(l=>l.weight!=null).weight
  await p.locator('.diary .primary').click();await p.waitForSelector('#sheet:not([open])',{state:'attached'})
  assert.deepEqual(last('cycle_write'),{p_day:k(0),p_data:{flow:'heavy',symptoms:['tired'],sex:['none','high_drive'],ovulation:'positive',water:1,temperature:36.62,weight:+(weight+.1).toFixed(1),note:'Slept <b>well</b>'}})
  await p.waitForSelector('.x-today .tag:has-text("Slept <b>well</b>")');assert.equal(await p.locator('.x-today b').count(),0,'a note is only words');await p.waitForSelector('.days7 .now.logged.written')
  // Taken back, the test strip that says ovulation moves the dates.
  logs=logs.filter(l=>l.day!==k(0));days=days.filter(d=>d!==k(0));logs.push({day:k(0),ovulation:'positive'});await p.evaluate(()=>document.querySelector('#rail [data-act=home]').click());await p.waitForSelector('.morning');await p.evaluate(()=>document.querySelector('#rail [data-act=cycle]').click());await p.waitForSelector('.mini[data-tone=lilac]:has-text("From the ovulation you noted")')
  // 13 days after it, not the usual 14: the temperature showed that in the cycle before.
  assert.match(await p.locator('.petals').innerText(),/Next period Jan 29/)
  await p.locator('[data-act=report]').click();const paper=await p.evaluate(()=>window.printed);assert.match(paper,/Cycle report[^]*28\.2 days on average \(27 to 29, over 5 cycles\)[^]*Cramps: 6 times[^]*ovulation test, positive/i);assert.ok(!/Slept|desire|weight/i.test(paper),'only what the report says it holds')
  // Goals: birth control hides the fertile days; pregnant counts the weeks from the last period.
  await p.locator('[data-act="goal:contraception"]').click();await p.waitForSelector('[data-act="goal:contraception"][aria-pressed=true]');assert.equal(await p.locator('.bar .fertile,.days7 .fertile,.mini[data-tone=lilac]').count(),0);assert.ok(!/Fertile window/.test(await p.locator('.petals').innerText()))
  await p.locator('[data-act="goal:pregnant"]').click();await p.waitForSelector('.pregnant');assert.deepEqual(last('cycle_goal'),{p_goal:'pregnant',p_since:k(-11)});since=k(-151)
  await c.close()
 }
 {
  const {p,c}=await open({width:393,height:852,sky:'night'});await p.waitForSelector('.pregnant h2:has-text("Week 21")');assert.match(await p.locator('.pregnant').innerText(),/as big as a carrot/);if(shots)await p.screenshot({path:shots+'/cyw-3.png'})
  assert.equal(await p.locator('.cycles,.minis').count(),0);goal='track';since=null;await p.evaluate(()=>document.querySelector('[data-act="goal:track"]').click());await p.waitForSelector('.cycles');assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),393)
  const press=await p.locator('.cycles [data-act=report]').evaluate(e=>{const r=e.getBoundingClientRect();return [r.height,getComputedStyle(e).borderRadius]});assert.ok(press[0]>=44&&parseFloat(press[1])>14,'a button like every other: '+press)
  if(shots){await p.locator('.cycles').scrollIntoViewIfNeeded();await p.screenshot({path:shots+'/cyw-4.png'})}
  const hits=await p.evaluate(()=>[...document.querySelectorAll('.days7 button')].map(b=>b.getBoundingClientRect()).every(r=>r.width>=40&&r.height>=44));assert.ok(hits,'big enough for a finger');await c.close()
 }
 {
  // Before the server knows the diary, the page is as it was. A partner's page never asks for it.
  ready=false;let {p,c}=await open();await p.waitForSelector('.petals .cycleRing b');assert.equal(await p.locator('.days7,.x-today').count(),0);await c.close()
  ready=true;shared=[{mine:false,owner:{id:mira.id,display_name:'Mira',username:'mira'},cycle_days:28,period_days:5,days:run(-3,3).map(day=>({day}))}];({p,c}=await open());await p.waitForSelector('#owner');calls.length=0;await p.locator('#owner').selectOption(mira.id);await p.waitForSelector('.petals h2:has-text("Mira")')
  assert.ok(!calls.some(x=>x[0]==='cycle_diary'));assert.equal(await p.locator('.days7,.x-today,.cycles').count(),0);await c.close()
 }
 assert.deepEqual(errors,[]);console.log('The cycle diary passed')
}finally{await b.close()}
