// Ask Whity against a pretend server: nothing goes before she agrees, only what she switched on, her stickers, the warning cards.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),uid='00000001-1111-4111-8111-111111111111',now=new Date('2027-01-15T12:00:00Z'),errors=[],asked=[]
const me={id:uid,display_name:'Riya Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},k=n=>new Date(+now+n*864e5).toISOString().slice(0,10)
const days=[-132,-104,-75,-48,-19].flatMap(s=>Array.from({length:5},(_,i)=>({day:k(s+i)}))),logs=[{day:k(-1),symptoms:['cramps'],feelings:['sad'],note:'my secret',weight:61,sex:['protected']}]
let answer=()=>({status:'ok',warning:null,mood:'love',text:'Yes, often.\n\nBodies are no clocks. <b>x</b>',next:['When should I worry?','What makes it late?']}),wait=0
async function open({width=393,height=852,sky='day',motion='calm'}={}){
 const c=await b.newContext({viewport:{width,height},locale:'en-US',timezoneId:'UTC',reducedMotion:'no-preference'}),p=await c.newPage();p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message))
 await p.clock.setFixedTime(now);await p.addInitScript(([s,m])=>{localStorage['mw-motion']=m;localStorage['mw-sky']=s},[sky,motion])
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}))
 await p.route('https://*.supabase.co/**',async r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  let json=[];if(name==='ask-whity'){asked.push(q.postDataJSON());if(wait)await new Promise(d=>setTimeout(d,wait));const a=answer();return a==='lost'?r.abort():r.fulfill({json:a,headers}).catch(()=>{})}
  if(name==='profiles')json=[me];if(name==='web_timezone')json='UTC';if(name==='web_inbox')json={};if(name==='unread_activity_count')json=0;if(name==='set_presence')json={status:'ok'};if(name==='call_command')json={state:'unavailable',items:[]}
  if(name==='cycle_get')json={mine:true,cycle_days:28,period_days:5,days};if(name==='cycle_diary')json={goal:'track',since:null,extras:{},logs}
  r.fulfill({json,headers}).catch(()=>{})
 })
 await p.goto('http://127.0.0.1:4173/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},uid)
 await p.goto('http://127.0.0.1:4173/');await p.waitForSelector('.morning');await p.waitForSelector('#splash',{state:'detached'});await p.evaluate(()=>document.querySelector('#rail [data-act=cycle]').click());await p.waitForSelector('.x-today .askcard')
 return {p,c,pic:async n=>{if(shots){await p.waitForTimeout(500);await p.screenshot({path:shots+'/ask-'+n+'.png'})}},say:async t=>{await p.locator('.askbox input').fill(t);await p.locator('.askbox button').click()}}
}
try{
 const {p,c,pic,say}=await open()
 await p.locator('.x-today [data-act=ask]').click();await p.waitForSelector('.askhi');assert.match(await p.locator('.askpage').innerText(),/AI by OpenAI[^]*without your name[^]*30 days[^]*not a doctor[^]*112/);assert.equal(await p.locator('.askbox').count(),0);await pic('consent')
 // The very lines that would be sent, and only what is switched on.
 await p.locator('.askmay summary').click();const lines=()=>p.locator('.askmay li').allInnerTexts();assert.match((await lines()).join(' '),/Cycle day 20\. Phase: luteal\.[^]*28, 29, 27, 29/);assert.ok(!(await lines()).join(' ').includes('cramps'))
 await p.locator('.askmay [name=felt]').evaluate(e=>e.click());assert.match((await lines()).at(-1),/Felt in the last 14 days: cramps 1x, sad 1x\./);assert.ok(!/secret|61|protected/.test((await lines()).join(' ')));assert.equal(asked.length,0,'nothing before she agrees')
 const told=await lines();await p.locator('[data-act=agree]').click();await p.waitForSelector('.whitysays');assert.match(await p.locator('.whitysays p').innerText(),/Hi Riya! Ask me anything/);assert.match(await p.locator('.whitysays img').getAttribute('src'),/pet\/tap\.webp$/);await pic('hello')
 // A suggestion, her thinking, her reply with its sticker, and what comes next.
 wait=700;await p.locator('.next .tag').first().click();await p.waitForSelector('.thinking img[src$="whity_thinking.webp"]');assert.equal(await p.locator('.askbox button').isDisabled(),true);await pic('thinking')
 await p.waitForSelector('.whitysays:nth-of-type(2) p');wait=0;assert.deepEqual(asked[0],{question:'Why am I so moody?',turns:[],facts:told});assert.equal(await p.locator('.whitysays p b').count(),0,'her words are only words');assert.match(await p.locator('.whitysays img').last().getAttribute('src'),/pet\/love\.webp$/);assert.match(await p.locator('.whitysays img').first().getAttribute('src'),/pet\/tap_still\.webp$/);assert.deepEqual(await p.locator('.next .tag').allInnerTexts(),['When should I worry?','What makes it late?']);await pic('reply')
 // Petting her: she reacts, says something, and goes back to what she was.
 const over=p.locator('.whitysays .over').last();await over.click();assert.equal(await over.locator('.word').innerText(),'Woof!');assert.match(await over.locator('img').getAttribute('src'),/pet\/tap\.webp\?1$/);await pic('petted');await over.click();assert.match(await over.locator('.word').innerText(),/tickles/);await over.locator('.word').waitFor({state:'detached'});assert.match(await over.locator('img').getAttribute('src'),/pet\/love\.webp$/)
 // What was said goes along, but not a warning's question; the card comes from the server's fixed rules.
 answer=()=>({status:'ok',warning:{kind:'crisis',title:'You are not alone',text:'Please talk to someone right now.'},mood:'comfort',text:null,next:[]});await say('something heavy');await p.waitForSelector('.warncard');assert.deepEqual(asked[1].turns.map(t=>t.who),['me','whity']);assert.deepEqual(await p.locator('.warncard a').evaluateAll(a=>a.map(x=>x.getAttribute('href'))),['tel:112','tel:14416']);await pic('warning')
 answer=()=>({status:'ok',warning:{kind:'bleeding',title:'Very heavy bleeding needs a doctor',text:'Today.'},mood:'comfort',text:'Please see a doctor first.',next:['a']});await say('I soak a pad every hour');await p.waitForSelector('text=Please see a doctor first.');assert.ok(!JSON.stringify(asked[2].turns).includes('heavy'));assert.equal(await p.locator('.warncard').count(),2)
 // No answer: she says so kindly and offers to try again.
 answer=()=>({status:'busy',warning:null});await say('Why?');await p.waitForSelector('.next .tag:has-text("Why?")');assert.match(await p.locator('.whitysays p').last().innerText(),/Try again in a moment/)
 answer=()=>'lost';await p.locator('.next .tag').click();await p.waitForSelector('text=can’t reach the internet');answer=()=>({status:'limited',warning:null});await p.locator('.next .tag').click();await p.waitForSelector('text=Let me nap');assert.equal(await p.locator('.next .tag').count(),0);assert.ok(!JSON.stringify(asked.at(-1).turns).includes('Why?'))
 assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth),393)
 // Switched off again, less is told; closed, the talk is gone; and she can stop it altogether.
 await p.locator('[data-act=look]').click();await p.locator('.askmay [name=dates]').evaluate(e=>e.click());await pic('look');answer=()=>({status:'ok',warning:null,mood:'laugh',text:'Hihi.',next:[]});await say('Joke?');await p.waitForSelector('text=Hihi.');assert.deepEqual(asked.at(-1).facts,['Felt in the last 14 days: cramps 1x, sad 1x.']);assert.match(await p.locator('.whitysays img').last().getAttribute('src'),/whity_laugh\.webp$/)
 await p.locator('#sheet [data-act=close]').click();await p.locator('.x-today [data-act=ask]').click();await p.waitForSelector('.asktalk');assert.equal(await p.locator('.mesays').count(),0);await p.locator('[data-act=look]').click();await p.locator('[data-act=leave]').click();await p.waitForSelector('.askhi');assert.equal(await p.locator('.askmay [name=dates]').isChecked(),true);await c.close();console.log('Asking Whity passed')
 // At night, on a computer, and with motion off.
 const n=await open({width:1280,height:860,sky:'night',motion:'off'});await n.p.locator('[data-act="tab:learn"]').click();await n.p.locator('.x-learn [data-act=ask]').click();await n.p.locator('[data-act=agree]').click();answer=()=>({status:'ok',warning:null,mood:'treat',text:'That is common. Your body asks for quick energy, and a biscuit is a very good friend. I would share mine.',next:['Is sugar bad for cramps?']});await n.say('Why sweets?');await n.p.waitForSelector('text=biscuit');assert.match(await n.p.locator('.whitysays img').last().getAttribute('src'),/pet\/treat_still\.webp$/);await n.pic('night');await n.c.close()
 assert.deepEqual(errors,[]);console.log('Whity at night and without motion passed')
}finally{await b.close()}
