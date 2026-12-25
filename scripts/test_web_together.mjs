// Time together on the website, against fixtures.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,site='http://127.0.0.1:4173',b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),me={id:'00000001-1111-4111-8111-111111111111',display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},riya={id:'00000002-1111-4111-8111-111111111111',display_name:'Riya <b>',username:'riya',level:'partner',label:'Girlfriend',since:'2026-01-01T00:00:00Z'},errors=[],asked=[]
let state={status:'ok',mine:false,theirs:true,this_phone:false,my_phone_ok:false,their_phone_ok:false,now:false,times:[]}
try{
 const c=await b.newContext({locale:'en-US',timezoneId:'Asia/Kolkata',viewport:{width:1000,height:1250}}),p=await c.newPage();p.setDefaultTimeout(9000);p.on('pageerror',e=>errors.push(e.message));p.on('dialog',d=>d.accept())
 await p.clock.setFixedTime(new Date('2026-12-25T10:00:00Z'))
 await p.addInitScript(()=>{localStorage['mw-motion']='calm';localStorage['mw-sky']='day'})
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}));await p.route('https://api.github.com/**',r=>r.fulfill({json:{}}))
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  let json=[];if(name==='profiles')json=[me];if(name==='list_friends')json=[riya];if(name==='list_friend_requests')json={incoming:[],outgoing:[]};if(name==='web_timezone')json='Asia/Kolkata';if(name==='web_inbox')json={};if(name==='unread_activity_count')json=0;if(name==='set_presence')json={status:'ok'};if(name==='call_command')json={state:'unavailable',items:[]};if(name==='web_chat')json={ok:true}
  if(name==='together_state')json=state
  if(name==='together_set'){asked.push(q.postDataJSON());state={...state,mine:false,now:false};json={status:'ok'}}
  if(name==='together_forget'){asked.push('forget');state={...state,times:[]};json={status:'ok'}}
  r.fulfill({json,headers}).catch(()=>{})
 })
 await p.goto(site+'/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 const open=async()=>{await p.goto(site);await p.waitForSelector('#splash',{state:'detached'});await p.locator('[data-act="people"],[data-act="tab:people"],[data-act="go:people"]').first().click();await p.locator('#page [data-act="open:'+riya.id+'"]').first().click();await p.locator('#sheet [data-act=together]').click();await p.waitForSelector('.together')}
 await open();assert.match(await p.locator('.together').innerText(),/Riya <b> wants to count your time together[^]*Nobody sees where you were[^]*Switch it on in the Android app/);assert.equal(await p.locator('.together [data-act=stop]').count(),0)
 state={...state,mine:true,my_phone_ok:true,their_phone_ok:true,now:true,times:[['2026-12-24T17:30:00+00:00','2026-12-24T20:30:00+00:00'],['2026-12-20T08:40:00+00:00','2026-12-20T14:10:00+00:00'],['2026-11-30T05:00:00+00:00','2026-11-30T05:45:00+00:00']]}
 await open();const text=await p.locator('.together').innerText();assert.match(text,/Together right now[^]*9 h 15 min[^]*This month[^]*8 h 30 min[^]*4 dates[^]*Longest: Dec 20, 2026, 5 h 30 min/);assert.match(text,/Fri, Dec 25[^]*12:00 AM – 2:00 AM[^]*2 h/)
 assert.equal(await p.locator('.month .met').count(),3);if(shots)await p.screenshot({path:shots+'/together.png'})
 await p.locator('[data-act="day:2026-12-20"]').click();assert.equal(await p.locator('.met-month .item').count(),1);assert.match(await p.locator('.met-month .item').innerText(),/2:10 PM – 7:40 PM/)
 await p.locator('[data-act=before]').click();await p.waitForSelector('.met-month h3:has-text("November 2026")');assert.equal(await p.locator('[data-act=before]').count(),0);assert.match(await p.locator('.met-month .item').innerText(),/45 min/)
 await p.locator('[data-act=stop]').click();await p.waitForSelector('.together .met-now:has-text("Not counting now")');assert.deepEqual(asked[0],{p_friend:riya.id,p_on:false})
 await p.locator('[data-act=forget]').click();await p.waitForSelector('.together:not(:has(.total))');assert.equal(asked[1],'forget')
 assert.deepEqual(errors,[]);console.log('Time together passed')
}finally{await b.close()}
