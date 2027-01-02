// Time together on the website, against fixtures.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,site='http://127.0.0.1:4173',b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'}),me={id:'00000001-1111-4111-8111-111111111111',display_name:'Sample',username:'sample',is_adult:true,gender:'female',avatar_path:null},riya={id:'00000002-1111-4111-8111-111111111111',display_name:'Riya <b>',username:'riya',level:'partner',label:'Girlfriend',since:'2026-01-01T00:00:00Z'},anya={id:'00000003-1111-4111-8111-111111111111',display_name:'Anya',username:'anya',level:'best_friend',label:null,since:'2026-01-01T00:00:00Z'},errors=[],asked=[]
let state={status:'ok',mine:false,theirs:true,this_phone:false,my_phone_ok:false,their_phone_ok:false,now:false,times:[]}
try{
 const c=await b.newContext({locale:'en-US',timezoneId:'Asia/Kolkata',viewport:{width:1000,height:1250}}),p=await c.newPage();p.setDefaultTimeout(9000);p.on('pageerror',e=>errors.push(e.message));p.on('dialog',d=>d.accept())
 await p.clock.setFixedTime(new Date('2026-12-25T10:00:00Z'))
 await p.addInitScript(()=>{localStorage['mw-motion']='calm';localStorage['mw-sky']='day'})
 await p.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:''}));await p.route('https://api.github.com/**',r=>r.fulfill({json:{}}))
 await p.route('https://*.supabase.co/**',r=>{
  const q=r.request(),name=new URL(q.url()).pathname.split('/').pop(),headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'};if(q.method()==='OPTIONS')return r.fulfill({status:204,headers})
  let json=[];if(name==='profiles')json=[me];if(name==='list_friends')json=[riya,anya];if(name==='list_friend_requests')json={incoming:[],outgoing:[]};if(name==='web_timezone')json='Asia/Kolkata';if(name==='web_inbox')json={};if(name==='unread_activity_count')json=0;if(name==='set_presence')json={status:'ok'};if(name==='call_command')json={state:'unavailable',items:[]};if(name==='web_chat')json={ok:true}
  if(name==='together_state')json=q.postDataJSON().p_friend===riya.id?state:{...state,now:false,times:state.times.slice(2)}
  if(name==='together_all')json={status:'ok',everyone:!!state.everyone,friends:state.mine?[{id:riya.id,mine:true,theirs:true,seconds:33300},{id:anya.id,mine:true,theirs:true,seconds:2700,last:'2026-11-30T05:45:00+00:00'},{id:'00000009-1111-4111-8111-111111111111',mine:true,theirs:true,seconds:60}]:[]}
  if(name==='together_everyone'){asked.push(q.postDataJSON());state={...state,mine:false,everyone:false,now:false};json={status:'ok'}}
  if(name==='call_times')json={status:'ok',seconds:112440,longest:8100,voice:19,video:42,months:[['2026-07',0],['2026-08',16560],['2026-09',14760],['2026-10',24480],['2026-11',33840],['2026-12',4320]]}
  if(name==='together_set'){asked.push(q.postDataJSON());state={...state,mine:false,now:false};json={status:'ok'}}
  if(name==='together_forget'){asked.push('forget');state={...state,times:[]};json={status:'ok'}}
  r.fulfill({json,headers}).catch(()=>{})
 })
 await p.goto(site+'/privacy.html');await p.evaluate(u=>{localStorage.setItem('mw-web-1',JSON.stringify({access_token:'x',refresh_token:'y',expires_at:9e12,user:{id:u}}));localStorage.setItem('mw-auto-sync:'+u,'1')},me.id)
 const open=async()=>{await p.goto(site);await p.waitForSelector('#splash',{state:'detached'});await p.locator('[data-act="people"],[data-act="tab:people"],[data-act="go:people"]').first().click();await p.locator('#page [data-act="open:'+riya.id+'"]').first().click();await p.locator('#sheet [data-act=together]').click();await p.waitForSelector('.together')}
 // Nobody is asked by a friend: the page says how each person says yes, once, on their own phone.
 await open();assert.match(await p.locator('.together').innerText(),/Not counting now[^]*Nothing yet[^]*Count your time together\?[^]*Nobody has to send a request, and nobody sees where you were[^]*Say yes in the Android app/);assert.equal(await p.locator('.together [data-act=stop],.together [data-act=stop-all]').count(),0)
 state={...state,mine:true,everyone:true,my_phone_ok:true,their_phone_ok:true,now:true,times:[['2026-12-24T17:30:00+00:00','2026-12-24T20:30:00+00:00'],['2026-12-20T08:40:00+00:00','2026-12-20T14:10:00+00:00'],['2026-11-30T05:00:00+00:00','2026-11-30T05:45:00+00:00']]}
 await open();const text=(await p.locator('.together').innerText()).replace(/\s+/g,' ');assert.match(text,/Together right now 9 h 15 min together with Riya <b> 8 h 30 min This month 4 dates You met 5 h 30 min Longest day Next: 10 h 45 min to go Last 7 days 8 h 30 min/);assert.match(text,/Fri, Dec 25 12:00 AM – 2:00 AM 2 h/)
 assert.equal(await p.locator('.tg-week .tg-bars span').count(),7);assert.equal(await p.locator('.tg-week .tg-bars .most').count(),1);assert.match(await p.locator('.tg-week .tg-bars span').nth(1).getAttribute('aria-label'),/Sunday, December 20, 2026, 5 h 30 min/)
 assert.equal(await p.locator('.month .met').count(),3);if(shots)await p.screenshot({path:shots+'/together.png',fullPage:true})
 await p.locator('[data-act="day:2026-12-20"]').click();assert.equal(await p.locator('.met-month .item').count(),1);assert.match(await p.locator('.met-month .item').innerText(),/2:10 PM – 7:40 PM/)
 await p.locator('[data-act=before]').click();await p.waitForSelector('.met-month h3:has-text("November 2026")');assert.equal(await p.locator('[data-act=before]').count(),0);assert.match(await p.locator('.met-month .item').innerText(),/45 min/)
 // The other friends, without somebody who isn't one any more, and the way to their page.
 assert.equal(await p.locator('.tg-others .line-row').count(),1);assert.match((await p.locator('.tg-others .line-row').innerText()).replace(/\s+/g,' '),/Anya Last time: Nov 30, 2026 45 min/);await p.locator('.tg-others .line-row').click();await p.waitForSelector('.tg-hero:has-text("together with Anya")')
 await open();await p.locator('[data-act=stop]').click();await p.waitForSelector('.together .met-now:has-text("Not counting now")');assert.deepEqual(asked[0],{p_friend:riya.id,p_on:false});assert.match(await p.locator('.together').innerText(),/You left Riya <b> out/)
 await p.locator('[data-act=stop-all]').click();await p.waitForSelector('.together:not(:has([data-act=stop-all]))');assert.deepEqual(asked[1],{p_on:false})
 await p.locator('[data-act=forget]').click();await p.waitForSelector('.tg-hero .none');assert.equal(asked[2],'forget')
 // Time on calls, in all and by month, on the page with the calls. And the next round number, as in the app.
 const sums=await p.evaluate(async id=>{const {callsWith}=await import('/contact.mjs'),{milestone}=await import('/together.mjs');await callsWith({id,display_name:'Riya'},'Riya');const at=m=>{const x=milestone(m*60000);return [x.hours,x.left/60000,x.part]};return {text:document.querySelector('.tg-talked').innerText.replace(/\s+/g,' '),bars:[...document.querySelectorAll('.tg-talked .tg-bars i')].map(e=>e.className+e.style.height),next:[at(0),at(60)[0],at(7584),at(60000),at(105000)]}},riya.id)
 assert.equal(sums.text,'31 h 14 min on calls together Jul Aug Sep Oct Nov Dec 1 h 12 min This month 2 h 15 min Longest call 61 Calls');assert.deepEqual(sums.bars.map(x=>x.replace(/[\d.]+%/,'')),['none','','','','','most'])
 assert.deepEqual(sums.next[0],[1,60,0]);assert.equal(sums.next[1],5);assert.deepEqual(sums.next[2].slice(0,2),[150,1416]);assert.deepEqual(sums.next[3],[1500,30000,0]);assert.deepEqual([sums.next[4][0],sums.next[4][2]],[2000,.5])
 if(shots)await p.screenshot({path:shots+'/call-times.png'})
 assert.deepEqual(errors,[]);console.log('Time together passed')
}finally{await b.close()}
