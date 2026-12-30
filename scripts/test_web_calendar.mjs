// The tear-off calendar, for plans and for the cycle, against fixtures. No account is used.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),id=n=>String(n).padStart(8,'0')+'-1111-4111-8111-111111111111'
const me={id:id(1),display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},mira={id:id(2),display_name:'Mira',username:'mira',level:'partner'}
// The 15th, so that there is always a day before and after it in the month.
const today=new Date();today.setDate(15);today.setHours(12,0,0,0)
const k=(n,from=today)=>{const d=new Date(from);d.setDate(d.getDate()+n);return [d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-')}
const monthName=n=>new Date(today.getFullYear(),today.getMonth()+n,1).toLocaleDateString('en-US',{month:'long'})
const event=(n,day,title,more)=>({id:id(n),mine:true,all_day:true,emoji:'📌',title,note:null,local_date:k(day),starts_at:k(day)+'T00:00:00Z',owner:me,my_status:'going',remind_minutes:null,participants:[],...more})
let events=[event(20,-6,'Gym 7am!',{emoji:'🌿'}),event(21,3,'Movie night',{mine:false,all_day:false,emoji:'📅',owner:mira,starts_at:k(3)+'T19:30:00'}),event(22,3,'Flight 09:40',{emoji:'💙'})],days=[-3,-2,-1,-31,-30,-29,-28].map(n=>({day:k(n)})),refuse=null
const calls=[],errors=[]
async function open(width,height,motion){
 const context=await b.newContext({viewport:{width,height},locale:'en-US',timezoneId:'UTC'}),p=await context.newPage();p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message));p.on('dialog',d=>d.accept())
 await p.clock.setFixedTime(today).catch(()=>{});await p.clock.resume?.().catch(()=>{})
 await p.addInitScript(m=>{localStorage['mw-motion']=m;localStorage['mw-sky']='day'},motion||'')
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://*.supabase.co/**',async r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'}
  if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  const a=q.postDataJSON()||{};calls.push([name,a]);let json=[]
  if(name==='profiles')json=[me]
  if(name==='list_friends')json=[mira]
  if(name==='web_timezone')json='UTC'
  if(name==='web_inbox')json={}
  if(name==='unread_activity_count')json=0
  if(name==='set_presence')json={status:'ok'}
  if(name==='call_command')json={state:'unavailable',items:[]}
  if(name==='list_events')json=events.filter(e=>e.local_date>=a.p_from&&e.local_date<=a.p_to)
  if(name==='create_event'){if(refuse)json={status:refuse};else{events.push({...event(30+events.length+calls.length,0,a.p_title),emoji:a.p_emoji,local_date:a.p_start_local.slice(0,10)});json={status:'ok'}}}
  if(name==='cancel_event'){events=events.filter(e=>e.id!==a.p_event);json={status:'ok'}}
  if(name==='cycle_get')json={mine:true,cycle_days:28,period_days:5,days}
  if(name==='cycle_mark'){days=a.p_on?[...days,...a.p_days.map(day=>({day}))]:days.filter(d=>!a.p_days.includes(d.day));json={status:'ok'}}
  r.fulfill({json,headers}).catch(()=>{})
 })
 await p.goto('http://127.0.0.1:4173/');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id);await p.reload();await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'})
 const top='[data-role=top] ',h={p,context,top,
  click:q=>p.locator(q).first().click(),title:()=>p.locator(top+'.toc-sheet .toc-title h2').textContent(),
  go:async tab=>{await p.evaluate(t=>document.querySelector('#rail [data-act='+t+']').click(),tab);await p.waitForSelector('#page[data-view='+tab+'] '+top+'.toc-hit')},
  is:async n=>{await p.waitForFunction(([q,m])=>document.querySelector(q)?.textContent.startsWith(m),[top+'.toc-sheet .toc-title h2',monthName(n)])},
  shut:()=>p.waitForSelector(top+'.toc-layer:not([data-zoom])').then(()=>p.waitForFunction(()=>!document.querySelector('.toc-layer-wrap.locked'))),
  pull:async(dx,dy)=>{const s=await p.locator('.toc-stack').boundingBox(),x=s.x+s.width-50,y=s.y+s.height-70;await p.mouse.move(x,y);await p.mouse.down();await p.mouse.move(x+dx/2,y+dy/2,{steps:6});await p.mouse.move(x+dx,y+dy,{steps:6});await p.waitForTimeout(160);await p.mouse.up()}}
 return h
}
const last=n=>calls.findLast(c=>c[0]===n)?.[1],count=n=>calls.filter(c=>c[0]===n).length
try{
 {
  const {p,context,top,click,go,is,shut,pull}=await open(1280,900)
  await go('calendar');await is(0);await p.waitForTimeout(2500)
  // The names of the days and the plans are where they belong.
  assert.equal(await p.locator(top+'.toc-sheet [data-today]').getAttribute('data-cell'),k(0));assert.equal(await p.locator(top+'.toc-sheet [data-note]').count(),2);assert.equal(await p.locator(top+'.toc-sheet .toc-more').textContent(),'+1')
  // Pulled far to the side, a sheet doesn't widen the page.
  const room=await p.locator('.toc-stack').boundingBox();await p.mouse.move(room.x+room.width-60,room.y+300);await p.mouse.down();await p.mouse.move(room.x+room.width+80,room.y+310,{steps:8});await p.waitForTimeout(150);assert.equal(await p.evaluate(()=>{scrollTo(200,0);const x=scrollX;scrollTo(0,0);return x}),0);await p.mouse.move(room.x+room.width-60,room.y+300,{steps:8});await p.waitForTimeout(150);await p.mouse.up();await p.waitForTimeout(400);if(await p.locator(top+'.toc-sheet .toc-title h2').textContent()!==monthName(0)+' '+today.getFullYear()){await click('[data-toc=back]')}await is(0);await p.waitForTimeout(1200)
  // A small tug springs back, a real one tears the month off, and the last month can be put back.
  await pull(-12,4);await p.waitForTimeout(500);await is(0);assert.equal(await p.locator(top+'.toc-sheet').evaluate(e=>e.style.clipPath),'')
  await pull(-190,60);await is(1);await p.waitForFunction(()=>!document.querySelector('[data-role=falling]'));assert.equal(await p.locator('.toc-stubs span').count(),1)
  assert.equal(await p.locator('.toc-layer-wrap').count(),2,'fallen sheets are cleared away')
  await click('[data-toc=back]');await is(0);await click('[data-toc=tear]');await is(1);await p.waitForSelector('.toc-today');await click('.toc-today');await is(0)
  // Dragging over a day never opens it.
  assert.equal(await p.locator('[data-zoom]').count(),0)
  console.log('Tearing off and putting back passed')
  // Pin, write, save, change and remove a note.
  await click(top+'.toc-hit[data-toc-day="'+k(0)+'"]');await click('.toc-ghost');const words=p.locator(top+'textarea');await words.fill('Buy flowers');await click('[data-toc="color:pink"]');if(shots){await p.waitForTimeout(800);await p.screenshot({path:shots+'/pad-note.png'})}
  refuse='invalid';await click('[data-toc=save]');await p.waitForSelector('#toast:has-text("invalid")');assert.equal(await words.inputValue(),'Buy flowers','nothing typed is lost');refuse=null
  await click('[data-toc=save]');await shut();assert.deepEqual(last('create_event'),{p_title:'Buy flowers',p_start_local:k(0)+'T00:00',p_all_day:true,p_emoji:'🌸'})
  await p.waitForSelector('.agendaView:has-text("Buy flowers")');assert.equal(await p.locator(top+'.toc-sheet [data-today] .toc-words').textContent(),'Buy flowers')
  await click('.toc-add:has-text("Edit the note")');await words.fill('Buy roses');const before=calls.length;await p.keyboard.press('Enter');await shut()
  const order=calls.slice(before).map(c=>c[0]).filter(n=>/_event$/.test(n));assert.deepEqual(order,['create_event','cancel_event'],'the new note is safe before the old one goes')
  await click(top+'.toc-hit[data-toc-day="'+k(0)+'"]');await words.fill('Not this');await p.waitForTimeout(700);await p.keyboard.press('Escape');await shut();assert.ok(events.some(e=>e.title==='Buy roses')&&!events.some(e=>e.title==='Not this'),'Escape changes nothing')
  await click(top+'.toc-hit[data-toc-day="'+k(0)+'"]');await click('[data-toc=drop]');await p.waitForSelector('.toc-ghost');await click('[data-toc=close]');await shut();assert.ok(!events.some(e=>e.title==='Buy roses'));assert.equal(await p.locator(top+'.toc-sheet [data-today][data-note]').count(),0)
  // A plan with a time is shown, not edited. The next note on that day can be.
  await click(top+'.toc-hit[data-toc-day="'+k(3)+'"]');await p.waitForSelector('.toc-date:text-matches("'+monthName(0)+' 18")');const sides=[]
  for(let i=0;i<2;i++){sides.push(await p.locator(top+'[data-active] :is(textarea,.toc-words)').evaluate(e=>e.tagName+':'+(e.value||e.textContent).replace(/\s/g,' ')));await click('[data-toc=turn]');await p.waitForTimeout(100)}
  assert.deepEqual(sides.sort(),['DIV:7:30 PM Movie night','TEXTAREA:Flight 09:40']);await p.waitForTimeout(700);await p.keyboard.press('Escape');await shut()
  await p.waitForSelector('.agendaView .plan:has-text("Movie night")');console.log('Pinning, changing and removing notes passed')
  // First and last days of a month open inside the sheet too.
  for(const d of [1,28]){const key=k(0).slice(0,8)+String(d).padStart(2,'0');await click(top+'.toc-hit[data-toc-day="'+key+'"]');await p.waitForFunction(()=>{const [c,s]=['[data-active]','.toc-stack'].map(q=>document.querySelector(q)?.getBoundingClientRect());return c&&c.width>300&&c.left>=s.left-2&&c.right<=s.right+2&&c.top>=s.top&&c.bottom<=s.bottom});await p.keyboard.press('Escape');await shut()}
  // The keyboard moves by day and by week.
  await p.locator(top+'.toc-sheet .toc-hit[data-toc-day="'+k(0)+'"]').focus();await p.keyboard.press('ArrowRight');await p.keyboard.press('ArrowDown');assert.equal(await p.evaluate(()=>document.activeElement.dataset.tocDay),k(8))
  // The cycle: log and remove a day. Days to come can be looked at, not logged.
  await go('cycle');await p.waitForSelector('.petals .cycleRing');assert.equal(await p.locator(top+'.toc-sheet .logged').count(),3);assert.ok(await p.locator(top+'.toc-sheet .fertile').count()>0)
  await click(top+'.toc-hit[data-toc-day="'+k(0)+'"]');await click('.toc-ghost');await p.waitForSelector(top+'[data-active] .toc-words:text-is("Period")');assert.deepEqual(last('cycle_mark'),{p_owner:null,p_days:[k(0)],p_on:true});if(shots){await p.waitForTimeout(900);await p.screenshot({path:shots+'/pad-cycle.png'})}
  await click('[data-toc=drop]');await p.waitForSelector('.toc-ghost');assert.equal(last('cycle_mark').p_on,false);await click('[data-toc=close]');await shut()
  const marks=count('cycle_mark');await click(top+'.toc-hit[data-toc-day="'+k(6)+'"]');await p.waitForSelector('.toc-ui[data-on]');assert.equal(await p.locator('.toc-ghost,.toc-primary').count(),0);await p.waitForTimeout(700);await p.keyboard.press('Escape');await shut();assert.equal(count('cycle_mark'),marks)
  await click('[data-toc=tear]');await is(1);assert.ok(await p.locator(top+'.toc-sheet .expected').count()>=4,'the next period is on the next sheet');if(shots)await p.screenshot({path:shots+'/pad-next.png'})
  await click('[data-act=begin]');await p.waitForFunction(()=>document.querySelector('.petals'));assert.deepEqual(last('cycle_mark').p_days,[k(0)]);days=days.filter(d=>d.day!==k(0));console.log('The cycle calendar passed')
  await context.close()
 }
 {
  // Phones, and no motion at all.
  const {p,context,top,click,go,is,shut}=await open(390,844,'off')
  await go('cycle');const y=()=>p.locator('.toc-stack').boundingBox().then(r=>Math.round(r.y+0));await p.locator(top+'.toc-hit[data-toc-day="'+k(0)+'"]').scrollIntoViewIfNeeded();const at=await y()
  await click(top+'.toc-hit[data-toc-day="'+k(0)+'"]');await click('.toc-ghost');await p.waitForSelector(top+'[data-active] .toc-words');assert.equal(await y(),at,'the pad stays where it is');await click('[data-toc=close]');await shut()
  await go('calendar');await click('[data-toc=tear]');await is(1);await click('[data-toc=back]');await is(0)
  await click('[data-toc="jump:'+(today.getMonth()+6)%12+'"]');await p.waitForFunction(m=>document.querySelector('[data-role=top] .toc-title h2').textContent.startsWith(m),new Date(2024,(today.getMonth()+6)%12,1).toLocaleDateString('en-US',{month:'long'}))
  for(const width of [390,320,820,1024]){await p.setViewportSize({width,height:840});await p.waitForTimeout(120);assert.ok(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth&&[...document.querySelectorAll('.toc-title,.toc-side,.toc-bind')].every(e=>e.scrollWidth<=e.clientWidth+1)),'overflows at '+width)}
  await context.close();console.log('Phone sizes and no motion passed')
 }
 assert.deepEqual(errors,[])
}finally{await b.close()}
