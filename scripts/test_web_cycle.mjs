// The cycle diary against fixtures: writing a page, what comes of it, goals, pregnancy, the report, and what a partner sees.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),id=n=>String(n).padStart(8,'0')+'-1111-4111-8111-111111111111',now=new Date('2027-01-15T12:00:00Z')
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},mira={id:id(2),display_name:'Mira',username:'mira',level:'partner'}
const k=n=>new Date(+now+n*864e5).toISOString().slice(0,10),run=(from,n)=>Array.from({length:n},(_,i)=>k(from+i)),errors=[],calls=[]
const starts=[-152,-124,-95,-68,-39,-11];let days=starts.flatMap(s=>run(s,5)),goal='track',since=null,shared=[],ready=true,extras={}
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
  if(name==='cycle_diary')json=ready?{goal,since,extras,logs}:{message:'no such function'}
  if(name==='cycle_write'){logs=logs.filter(l=>l.day!==a.p_day);if(Object.keys(a.p_data).length)logs.push({day:a.p_day,...a.p_data});if(['light','medium','heavy'].includes(a.p_data.flow)&&!days.includes(a.p_day))days=[...days,a.p_day];json={status:'ok'}}
  if(name==='cycle_keep'){if(a.p_value==null)delete extras[a.p_key];else extras={...extras,[a.p_key]:a.p_value};json={status:'ok'}}
  if(name==='cycle_goal'){goal=a.p_goal;since=a.p_since;json={status:'ok'}}
  r.fulfill({status:name==='cycle_diary'&&!ready?404:200,json,headers}).catch(()=>{})
 })
 await p.goto('http://127.0.0.1:4173/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 await p.goto('http://127.0.0.1:4173/');await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'});await p.evaluate(()=>document.querySelector('#rail [data-act=cycle]').click())
 const tab=async n=>{await p.locator('[data-act="tab:'+n+'"]').click();await p.waitForSelector('.cytab[data-tab='+n+']:not([hidden])')}
 return {p,c,tab,last:n=>calls.findLast(x=>x[0]===n)?.[1]}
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
  // Marked just now: what is on the page stays where it is, and she comes below it.
  days=usual;const late=await open({height:1500});await late.p.waitForSelector('.petals [data-act=begin]');assert.equal(await late.p.locator('.care').count(),0)
  await late.p.locator('.petals [data-act=begin]').scrollIntoViewIfNeeded();await late.p.waitForTimeout(900);const place=()=>late.p.locator('.petals').boundingBox().then(r=>r.y),at=await place();days=[...usual,k(0)]
  await late.p.locator('[data-act=begin]').click();await late.p.waitForSelector('.x-care-later .care');assert.equal(await place(),at);await late.c.close()
  days=usual;console.log('Whity’s care on period days passed')
 }
 {
  const {p,c,last,tab}=await open();await p.waitForSelector('.days7 .now');assert.equal(await p.locator('.care').count(),0,'only on period days')
  assert.equal(await p.locator('.days7 button').count(),7);assert.equal(await p.locator('.days7 button:disabled').count(),3,'days to come can’t be written')
  assert.match(await p.locator('.petals').innerText(),/give or take a day/);assert.match(await p.locator('.cycles').innerText(),/Regular: between 27 and 29 days/);assert.match(await p.locator('.petals .sure').innerText(),/Most likely[^]*sure/)
  assert.match(await p.locator('.x-today .felt').innerText(),/You may feel today[^]*Happy[^]*%/);assert.match(await p.locator('.mini[data-tone=lilac]').innerText(),/High[^]*Never use it as birth control/i)
  assert.equal(await p.locator('.patterns tbody tr').count(),5);assert.ok(await p.locator('.patterns tr:has-text("Cramps") [data-part=period]').innerText()>=5)
  await tab('insights');assert.ok(await p.locator('.chart polyline').count());await p.locator('[data-act="chart:weight"]').click();await p.waitForSelector('[data-act="chart:weight"][aria-pressed=true]')
  if(shots)await p.locator('#page').evaluate(async(e)=>{e.scrollTop=0}),await p.screenshot({path:shots+'/cyw-1.png'})
  await tab('today')
  // A page: what can't be true together isn't, numbers step from the last ones, and it is kept whole.
  await p.locator('.x-today [data-act^=page]').click();await p.waitForSelector('.diary');const tap=(f,w)=>p.locator('[data-field='+f+'] [data-word='+w+']').click()
  await tap('flow','light');await tap('flow','heavy');await tap('symptoms','cramps');await tap('symptoms','fine');await tap('symptoms','tired');assert.equal(await p.locator('[data-word=itching]').isVisible(),false);await p.locator('.diary .find input').fill('itch');assert.equal(await p.locator('.diary [data-word]:visible').count(),1);await tap('symptoms','itching');await tap('symptoms','itching');await p.locator('.diary .find input').fill('');await tap('sex','protected');await tap('sex','none');await tap('sex','high_drive');await tap('ovulation','positive')
  await p.locator('[aria-label="More: Weight (kg)"]').click();await p.locator('[aria-label="More: Weight (kg)"]').click();await p.locator('[aria-label="More: Glasses of water"]').click();await p.locator('[name=temperature]').fill('36.62');await p.locator('[name=note]').fill('  Slept <b>well</b> ')
  if(shots)await p.screenshot({path:shots+'/cyw-2.png'})
  const weight=logs.findLast(l=>l.weight!=null).weight
  await p.locator('.diary .primary').click();await p.waitForSelector('#sheet:not([open])',{state:'attached'})
  assert.deepEqual(last('cycle_write'),{p_day:k(0),p_data:{flow:'heavy',symptoms:['tired'],sex:['none','high_drive'],ovulation:'positive',water:1,temperature:36.62,weight:+(weight+.1).toFixed(1),note:'Slept <b>well</b>'}})
  await p.waitForSelector('.x-today .tag:has-text("Slept <b>well</b>")');assert.equal(await p.locator('.x-today .tag b').count(),0,'a note is only words');await p.waitForSelector('.days7 .now.logged.written')
  // Taken back, the test strip that says ovulation moves the dates.
  logs=logs.filter(l=>l.day!==k(0));days=days.filter(d=>d!==k(0));logs.push({day:k(0),ovulation:'positive'});await p.evaluate(()=>document.querySelector('#rail [data-act=home]').click());await p.waitForSelector('.morning');await p.evaluate(()=>document.querySelector('#rail [data-act=cycle]').click());await p.waitForSelector('.mini[data-tone=lilac]:has-text("From the ovulation you noted")')
  // 13 days after it, not the usual 14: the temperature showed that in the cycle before.
  assert.match(await p.locator('.petals').innerText(),/Next period Jan 29/)
  await tab('insights');await p.locator('.cycles [data-act=report]').click();const paper=await p.evaluate(()=>window.printed);assert.match(paper,/Cycle report[^]*28\.2 days on average \(27 to 29, over 5 cycles\)[^]*Cramps: 6 times[^]*ovulation test, positive/i);assert.ok(!/Slept|desire|weight/i.test(paper),'only what the report says it holds')
  // Goals: birth control hides the fertile days; pregnant counts the weeks from the last period.
  await tab('settings');await p.locator('[data-act="goal:contraception"]').click();await p.waitForSelector('[data-act="goal:contraception"][aria-pressed=true]');assert.equal(await p.locator('.bar .fertile,.days7 .fertile,.mini[data-tone=lilac]').count(),0);assert.ok(!/Fertile window/.test(await p.locator('.petals').innerText()))
  await p.locator('[data-act="goal:pregnant"]').click();await p.waitForSelector('[data-act="goal:pregnant"][aria-pressed=true]');await tab('today');await p.waitForSelector('.pregnant');assert.deepEqual(last('cycle_goal'),{p_goal:'pregnant',p_since:k(-11)});since=k(-151)
  await c.close()
 }
 {
  const {p,c,tab}=await open({width:393,height:852,sky:'night'});await p.waitForSelector('.pregnant h2:has-text("Week 21")');assert.match(await p.locator('.pregnant').innerText(),/as big as a carrot/);if(shots)await p.screenshot({path:shots+'/cyw-3.png'})
  assert.equal(await p.locator('.cycles,.minis:not(.two)').count(),0);goal='track';since=null;await p.evaluate(()=>document.querySelector('[data-act="goal:track"]').click());await tab('insights');await p.waitForSelector('.cycles');assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),393)
  // At night the pastel cards are dark and their words light: each pair far enough apart to read.
  for(const n of ['today','insights']){await tab(n);const pale=await p.evaluate(()=>{
   const rgb=c=>{const x=document.createElement('canvas').getContext('2d');x.fillStyle=c;x.fillRect(0,0,1,1);return [...x.getImageData(0,0,1,1).data]},lum=c=>{const f=v=>(v/=255)<=.03928?v/12.92:((v+.055)/1.055)**2.4;return .2126*f(c[0])+.7152*f(c[1])+.0722*f(c[2])}
   const ground=e=>{for(;e;e=e.parentElement){const c=rgb(getComputedStyle(e).backgroundColor);if(c[3]>200)return c}return [0,0,0]}
   return [...document.querySelectorAll('.petals :is(strong,p,h2,small),.tone :is(strong,p,h2,small)')].filter(e=>e.offsetParent&&e.textContent.trim()).filter(e=>{const a=lum(rgb(getComputedStyle(e).color)),b=lum(ground(e));return (Math.max(a,b)+.05)/(Math.min(a,b)+.05)<4.5}).map(e=>e.textContent)
  });assert.deepEqual(pale,[],'too pale to read')}
  const press=await p.locator('.cycles [data-act=report]').evaluate(e=>{const r=e.getBoundingClientRect();return [r.height,getComputedStyle(e).borderRadius]});assert.ok(press[0]>=44&&parseFloat(press[1])>14,'a button like every other: '+press)
  if(shots){await p.locator('.cycles').scrollIntoViewIfNeeded();await p.screenshot({path:shots+'/cyw-4.png'})}
  await tab('today');const hits=await p.evaluate(()=>[...document.querySelectorAll('.days7 button')].map(b=>b.getBoundingClientRect()).every(r=>r.width>=40&&r.height>=44));assert.ok(hits,'big enough for a finger');await c.close()
 }
 {
  // The four parts: stories, forecasts, self-checks, courses and a calm minute.
  goal='track';extras={};const {p,c,last,tab}=await open({width:393,height:852}),pic=async n=>{if(shots){await p.waitForTimeout(250);await p.screenshot({path:shots+'/cyp-'+n+'.png'})}},press=n=>p.getByRole('button',{name:n,exact:true}).click(),closed=()=>p.waitForSelector('#sheet:not([open])',{state:'attached'})
  await p.waitForSelector('.storyrow button');assert.equal(await p.locator('.storyrow button').count(),5);await pic('today')
  await p.locator('.storyrow button').first().click();await p.waitForSelector('.story article');await pic('story');const first=await p.locator('.story h3').innerText();await press('Next');assert.notEqual(await p.locator('.story h3').innerText(),first);await p.locator('.story [data-act=keep]').click();await p.waitForSelector('.story [data-act=keep].primary');assert.equal(last('cycle_keep').p_value.length,1)
  await press('Next');assert.match(await p.locator('.story').innerText(),/Written by us/);await press('Next');assert.equal(last('cycle_keep').p_key,'read');assert.equal(Object.values(last('cycle_keep').p_value)[0],k(0));await press('Close').catch(()=>p.locator('#sheet [data-act=close]').click());await closed();assert.equal(await p.locator('.storyrow .seen').count(),1)
  await p.locator('.x-today [data-act=forecast]').click();await p.waitForSelector('.cypage .curve');assert.ok(await p.locator('.cypage .curve').count()>=1);assert.match(await p.locator('.cypage').innerText(),/In \d of your last \d cycles/);await pic('forecast');await p.locator('#sheet [data-act=close]').click();await closed()
  await tab('calendar');await p.waitForSelector('.toc-stack');await p.waitForSelector('.dayof');assert.match(await p.locator('.dayof').innerText(),/Jan 15 · Day 12/);await pic('calendar')
  await tab('insights');assert.match(await p.locator('.trend').innerText(),/28 days[^]*Regular/);assert.equal(await p.locator('.trendbars>div').count(),5);assert.match(await p.locator('.monthly').innerText(),/January in short[^]*5 period days/);await p.locator('.monthly [data-act^=month]').click();await p.waitForSelector('.monthly h2:has-text("December")');await pic('insights')
  await p.locator('[data-act="check:pcos"]').click();await p.waitForSelector('.ask');await pic('check');for(const a of ['Yes','No','Yes','No','I don’t know'])await press(a);await p.waitForSelector('.result h3:has-text("Several signs match")');assert.deepEqual(last('cycle_keep'),{p_key:'checks',p_value:{irregular:'yes',extra_hair:'no',acne_lasting:'yes',hair_thinning:'no',scan_ovaries:'unsure'}});await pic('result')
  await p.locator('.cypage [data-act=report]').click();await closed();assert.match(await p.evaluate(()=>window.printed),/Self-check: Could it be PCOS\?[^]*Irregular cycles: yes[^]*Extra hair: no/i)
  await tab('learn');assert.equal(await p.locator('.read[data-act^=read]').count(),5);await pic('learn');await p.locator('[data-act="shelf:saved"]').click();assert.equal(await p.locator('.x-learn .reads .read[data-act^=read]').count(),1);await p.locator('[data-act="shelf:body"]').click();assert.ok(await p.locator('.x-learn .reads .read[data-act^=read]').count()>8);await p.locator('[data-act="shelf:"]').click()
  await p.locator('[data-act="course:easier"]').click();await p.waitForSelector('.line-link.shut');await pic('course');await press('Start today’s');await p.waitForSelector('.session');await press('Done for today');await p.waitForSelector('.cypage .shut:has-text("opens at midnight")');assert.equal(last('cycle_keep').p_value.easier.length,1);assert.match(last('cycle_keep').p_value.easier[0],/^2027-01-15T\d\d:\d\d$/);await p.locator('#sheet [data-act=close]').click();await closed();assert.match(await p.locator('[data-act="course:easier"]').innerText(),/1 of 7 done/)
  await p.locator('[data-act=calm]').click();await p.waitForSelector('.breath strong:has-text("Breathe in")');await p.locator('[data-act="sound:waves"]').click();await p.waitForSelector('[data-act="sound:waves"][aria-pressed=true]');await p.waitForFunction(()=>document.querySelector('.breath strong').textContent==='Breathe out');await pic('calm');await p.locator('#sheet [data-act=close]').click();await closed()
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),393)
  // All of it as a table.
  await tab('settings');const file=p.waitForEvent('download');await p.locator('[data-act=takeout]').click();assert.equal((await file).suggestedFilename(),'meyouww-cycle-'+k(0)+'.csv')
  await c.close();console.log('Stories, forecasts, checks, courses and calm passed')
 }
 {
  // Trying, the pill, and pregnancy.
  goal='conceive';extras={};let o=await open({width:393,height:852});await o.p.waitForSelector('.trying');assert.match(await o.p.locator('.trying').innerText(),/%[^]*chance of a pregnancy/);assert.ok(await o.p.locator('.x-goal .curve').count()>=1);if(shots)await o.p.screenshot({path:shots+'/cyp-trying.png',fullPage:false});await o.c.close()
  goal='contraception';const old=logs;logs=[...logs.filter(l=>l.day<k(-8)),...[-8,-7,-6,-5,-4,-1].map(n=>({day:k(n),pill:true}))];o=await open({width:393,height:852});let {p,c,last}=o
  await p.waitForSelector('.x-goal [data-act=method]');await p.locator('.x-goal [data-act=method]').click();await p.waitForSelector('.choice');await p.locator('.choice:has([value=pill24])').click();await p.locator('[name=start]').fill(k(-8));await p.locator('[name=at]').fill('20:30');if(shots)await p.screenshot({path:shots+'/cyp-method.png'});await p.locator('.cypage .primary').click();await p.waitForSelector('.pack')
  assert.deepEqual(last('cycle_keep'),{p_key:'method',p_value:{type:'pill24',start:k(-8),at:'20:30'}});assert.match(await p.locator('.method').innerText(),/Day 9/);assert.deepEqual([await p.locator('.pack .got').count(),await p.locator('.pack .rest').count(),await p.locator('.pack .gone').count()],[6,4,2])
  // Two in a row were forgotten and the next was taken: only the protection counts.
  const help=await p.locator('.missed').innerText();assert.match(help,/Missed 2\?[^]*condoms[^]*leaflet/i);assert.ok(!/Take the last one/.test(help));if(shots)await p.screenshot({path:shots+'/cyp-pill.png'})
  await p.locator('.method .primary[data-act^=took]').click();await p.waitForFunction(()=>document.querySelectorAll('.pack .got').length===7);assert.deepEqual(last('cycle_write'),{p_day:k(0),p_data:{pill:true}})
  await p.locator('.missed [data-act^=took]').click();await p.waitForSelector('.missed',{state:'detached'});assert.equal(await p.locator('.pack .got').count(),9);assert.equal(await p.locator('.days7 .fertile').count(),0);await c.close()
  logs=old;goal='pregnant';since=k(-(37*7));({p,c}=await open({width:393,height:852}));await p.waitForSelector('.x-kicks .primary');await p.locator('.x-kicks .primary').click();await p.locator('.x-kicks .primary').click();assert.match(await p.locator('.x-kicks').innerText(),/2 movements/)
  await p.locator('.x-labour .primary').click();await p.waitForSelector('.x-labour .count');await p.waitForTimeout(1100);await p.getByRole('button',{name:'It is over'}).click();assert.equal((await p.evaluate(()=>JSON.parse(localStorage['mw-count-labour']))).length,1);assert.ok(!calls.some(([n,a])=>JSON.stringify(a).includes('kicks')),'counting stays here')
  if(shots)await p.screenshot({path:shots+'/cyp-pregnant.png'});await c.close();goal='track';since=null;console.log('Trying, the pill and pregnancy passed')
 }
 {
  // Before the server knows the diary, the page is as it was. A partner's page never asks for it.
  ready=false;let {p,c}=await open();await p.waitForSelector('.petals .cycleRing b');assert.equal(await p.locator('.days7,.x-today').count(),0);await c.close()
  ready=true;shared=[{mine:false,owner:{id:mira.id,display_name:'Mira',username:'mira'},cycle_days:28,period_days:5,days:run(-3,3).map(day=>({day}))}];({p,c}=await open());await p.waitForSelector('#owner');calls.length=0;await p.locator('#owner').selectOption(mira.id);await p.waitForSelector('.petals h2:has-text("Mira")')
  assert.ok(!calls.some(x=>x[0]==='cycle_diary'));assert.equal(await p.locator('.days7,.x-today,.cycles,.cytabs').count(),0);assert.match(await p.locator('.x-partner').innerText(),/How to help today[^]*Good to know[^]*What you never see/);if(shots)await p.screenshot({path:shots+'/cyp-hers.png'});await c.close()
 }
 assert.deepEqual(errors,[]);console.log('The cycle diary passed')
}finally{await b.close()}
