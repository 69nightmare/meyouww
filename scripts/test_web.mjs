import test from 'node:test'
import assert from 'node:assert/strict'
import {randomBytes,createDecipheriv} from 'node:crypto'
import { createRequire } from 'node:module'
import { readFileSync } from 'node:fs'
import {openManifest,projectHistory,downloadManifest,backupBase,finishBackup,combineManifests,manifestName} from '../web/drive.mjs'
import {phone,driveBackup} from './web_fixture.mjs'
import {combine,adapt} from '../web/transfer.mjs'
import { ChatWindow, pairing, connect } from '../web/link.mjs'

const read = file => readFileSync(new URL('../web/' + file, import.meta.url), 'utf8')
const qrcode = createRequire(import.meta.url)('../web/vendor/qrcode.js')

test('static page references local assets and has matching controls', () => {
  const html = read('mirror.html')
  for (const [,file] of html.matchAll(/(?:src|href)="([^"#]+)"/g)) {
    if (file !== '/' && !file.startsWith('https:')) assert.ok(read(file).length)
  }
  for (const [,id] of read('app.mjs').matchAll(/\$\('([^']+)'\)/g)) assert.ok(html.includes('id="'+id+'"'), id)
  assert.doesNotMatch(read('app.mjs')+read('link.mjs'),/innerHTML|localStorage|sessionStorage|indexedDB|service_role/)
})

test('atomic rolling window with older pins and no duplicates', () => {
  const w = new ChatWindow()
  let rows = Array.from({length:160},(_,id)=>({id, saved:id===5, starred:id===5 || id===15 || id===150}))
  const order = rows.map(row => row.id)
  w.accept({rows})
  assert.equal(w.rows.length,0)
  w.accept({order:[...order,150],end:true})
  assert.deepEqual(w.rows.map(row=>row.id),[5,15,...order.slice(-100)])
  w.accept({rows:[{id:160,text:'new'}],order:[5,15,...order.slice(-99),160],end:true})
  assert.equal(w.rows.length,102)
  assert.equal(w.rows.at(-1).text,'new')
  w.accept({order:[160],end:true})
  assert.equal(w.rows.length,1)
  w.accept({end:true})
  assert.equal(w.rows.length,0)
})

test('QR generation, directional encryption, replay and tamper rejection', async () => {
  const p = await pairing()
  const qr = qrcode(0,'M')
  qr.addData(p.qr,'Byte')
  qr.make()
  assert.ok(qr.getModuleCount() <= 65)
  const device = phone(p.qr)
  const hello = device.encode({type:'pair',code:'123456'})
  assert.equal((await p.open(hello)).code,'123456')
  await assert.rejects(p.open(hello))
  const frame = device.encode({type:'linked'})
  await assert.rejects(p.open({...frame,body:frame.body.slice(4)}))
  assert.equal((await p.open(frame)).type,'linked')
  const message = {type:'send',text:'नमस्ते 🌷'}
  assert.deepEqual(device.decode(await p.seal(message)),message)
})

test('pairing requires confirmation, streams only after approval and logs out', {timeout:5000}, async t => {
  let device, socket, topic, relay = [], events=[]
  const previous = globalThis.WebSocket
  class FakeSocket {
    static OPEN = 1
    readyState = 1
    constructor() { socket=this; queueMicrotask(()=>this.onopen()) }
    send(text) {
      const m = JSON.parse(text)
      topic = m.topic
      if (m.event==='phx_join') return this.onmessage({data:JSON.stringify({event:'phx_reply',ref:'1',payload:{status:'ok'}})})
      relay.push(device.decode(m.payload.payload))
    }
    close(){ this.readyState=3 }
  }
  globalThis.WebSocket=FakeSocket
  const link=connect(event=>events.push(event))
  t.after(()=>{link.close(); globalThis.WebSocket=previous})
  const waitFor=async check=>{ for(let i=0;i<100;i++){ if(check())return; await new Promise(r=>setTimeout(r,10)) }assert.fail('timeout') }
  const send = msg=>socket.onmessage({data:JSON.stringify({topic,event:'broadcast',payload:{event:'phone',payload:device.encode(msg)}})})
  await waitFor(()=>events[0]?.type==='qr')
  device=phone(events[0].value)
  send({type:'pair',code:'125904'})
  await waitFor(()=>relay[0]?.type==='seen')
  await link.send({type:'open',id:'no'})
  assert.equal(relay.length,1)
  send({type:'linked'})
  send({type:'chats',end:true})
  await waitFor(()=>events.at(-1)?.type==='chats')
  await link.send({type:'open',id:'yes'})
  assert.equal(relay.at(-1).id,'yes')
  await link.logout()
  assert.equal(relay.at(-1).type,'bye')
  assert.equal(socket.readyState,3)
})

// Optional integration check. Two throwaway participants, no account, no database reads.
test('public broadcast carries the browser handshake end to end', {
  skip: process.env.MEYOUWW_TEST_RELAY !== '1', timeout:25000
}, async t => {
  const endpoint = read('link.mjs').match(/const endpoint = '([^']+)'/)[1]
  let socket, finished = false
  const result = Promise.withResolvers()
  const link = connect(event => {
    if (event.type === 'ended' && !finished) result.reject(new Error(event.reason))
    if (event.type === 'linked') {
      finished = true
      result.resolve()
    }
    if (event.type !== 'qr') return
    const topic = 'realtime:mw-' + event.value.split(':')[2]
    const device = phone(event.value)
    socket = new WebSocket(endpoint)
    let ref = 0
    function push(event,payload) {
      socket.send(JSON.stringify({topic,event,payload,ref:String(++ref),join_ref:'1'}))
    }
    function transmit(data) {
      push('broadcast',{type:'broadcast',event:'phone',payload:device.encode(data)})
    }
    socket.onopen = () => push('phx_join',{config:{broadcast:{ack:false,self:false},presence:{enabled:false},private:false}})
    socket.onmessage = ({data}) => {
      const wire=JSON.parse(data)
      if (wire.event === 'phx_reply' && wire.ref === '1') {
        assert.equal(wire.payload.status,'ok')
        transmit({type:'pair',code:'123456'})
      } else if (wire.event === 'broadcast' && wire.payload.event === 'web') {
        const msg = device.decode(wire.payload.payload)
        if (msg.type === 'seen') transmit({type:'linked'})
      }
    }
    socket.onerror = () => result.reject(new Error('Phone could not join'))
  })
  t.after(()=>{link.close();socket?.close()})
  await result.promise
  await link.logout()
})

import {generate,seal,openBox} from '../web/boxes.mjs'
test('browser envelopes open separately for each participating device',async()=>{
  const alice=await generate(),bob=await generate()
  assert.equal(alice.secret.extractable,false)
  const id=crypto.randomUUID(),by=crypto.randomUUID()
  const content={text:'A little hello',reply:'Hi',art:'🖼'}
  const payload=await seal(content,id,by,[alice,bob])
  assert.ok(!JSON.stringify(payload).includes(content.text))
  assert.equal(payload.iv.length,16)
  for(const k of [alice,bob]){
    const row={...payload,key:payload.keys[k.device],id,by}
    assert.deepEqual(await openBox(row,k.secret),content)
  }
})
test('Stickers go by the same names as on the phone',async()=>{
 const {album,sets,live,pictureOf,phoneName}=await import('../web/whity.mjs')
 const kotlin=readFileSync(new URL('../core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/component/Whity.kt',import.meta.url),'utf8')
 const phone=[...kotlin.matchAll(/^\s+([A-Z]\w*)\(R\.drawable\.whity_(\w+), R\.string/gm)].map(m=>[m[1],m[2]])
 assert.equal(phone.length,224)
 assert.deepEqual([...album],phone)
 const titles=[...readFileSync(new URL('../core/designsystem/src/main/res/values/strings.xml',import.meta.url),'utf8').matchAll(/whity_pack_\d+">([^<]*)</g)].map(m=>m[1].replace('&amp;','&'))
 assert.deepEqual(sets.map(s=>s[0]),titles)
 assert.deepEqual(sets.flatMap(s=>s[1]),phone.map(s=>s[1]))
 assert.deepEqual([...live],[...kotlin.matchAll(/live = R\.raw\.whity_live_(\w+)/g)].map(m=>m[1]))
 assert.deepEqual([sets[1][0],sets[1][1][0],sets.at(-1)[1].at(-1)],['Moods','p06_01','p24_16'])
 assert.deepEqual([pictureOf('whity:MoodWave'),pictureOf('p06_01'),pictureOf('whity:LoveYou'),pictureOf('FromTheFuture')],['p06_01','p06_01','love_you',undefined])
 assert.deepEqual([phoneName('p06_01'),phoneName('hi'),phoneName('MoodWave')],['MoodWave','Hi','MoodWave'])
})
test('A message under a recent drawing is kept, however old',async()=>{
 const {combine}=await import('../web/transfer.mjs')
 const at=n=>new Date(1700000000000+n*1000).toISOString()
 const rows=Array.from({length:150},(_,i)=>({id:'r'+i,at:at(i),content:{text:'x'}}))
 rows[149].content={drawing:{marks:[{anchor:'m:r120'},{anchor:'m:r3'}]}};rows[3].content={drawing:{marks:[{anchor:'m:r1'}]}}
 assert.deepEqual(combine(rows,[]).slice(0,3).map(r=>r.id),['r1','r3','r50'])
})
test('a message’s light: not there yet, arrived, read',async()=>{
 const {stateOf}=await import('../web/lights.mjs'),at='2026-12-26T09:00:00Z',before='2026-12-26T08:00:00Z',after='2026-12-26T10:00:00Z',row={at}
 assert.equal(stateOf(row),'sent');assert.equal(stateOf(row,[{delivered:before,read:null,of:1}]),'sent');assert.equal(stateOf(row,[{delivered:after,read:before,of:1}]),'delivered');assert.equal(stateOf(row,[{delivered:after,read:after,of:1}]),'read')
 // Whoever answers has read it. In a group everyone has to.
 assert.equal(stateOf(row,[],Date.parse(after)),'read');assert.equal(stateOf(row,[],Date.parse(before)),'sent')
 assert.equal(stateOf(row,[{delivered:after,read:after,of:2}],Date.parse(after)),'sent');assert.equal(stateOf(row,[{delivered:after,read:after,of:2},{delivered:after,read:null,of:2}]),'delivered')
 // Nothing is claimed about what the phone sent itself, or about messages from before there were lights.
 // Sent from the phone, or long ago: the server knows about those too. Only a restored copy it never saw has none.
 assert.equal(stateOf({at,native:true}),'sent');assert.equal(stateOf({at,native:true},[{delivered:after,read:null,of:1}]),'delivered');assert.equal(stateOf({at:'2026-11-20T09:00:00Z'}),'sent')
 assert.equal(stateOf({at,archive:true}),'');assert.equal(stateOf({at,archive:true},[{delivered:after,read:null,of:1}]),'delivered')
})
test('pages load their files side by side, and keep what does not change',()=>{
 const read=f=>readFileSync(new URL('../web/'+f,import.meta.url),'utf8')
 const reach=(names,seen=new Set())=>{for(const n of names)if(!seen.has(n)){seen.add(n);reach([...read(n+'.mjs').matchAll(/^import .*from '\.\/([\w-]+)\.mjs'/gm)].map(m=>m[1]),seen)}return seen}
 const first=reach(['world']),all=reach(['world','desk','signin'])
 for(const page of ['index.html','phone.html'])assert.deepEqual([...read(page).matchAll(/modulepreload" href="([\w-]+)\.mjs/g)].map(m=>m[1]).sort(),[...first].sort(),page)
 const later=/if\(signedIn\)'([^']+)'/.exec(read('early.js'))[1].split(' ')
 assert.deepEqual(later.sort(),[...all].filter(n=>!first.has(n)).sort())
 const rules=JSON.parse(read('vercel.json')).headers.map(h=>[new RegExp('^'+h.source+'$'),h.headers.find(x=>x.key==='Cache-Control')?.value]).filter(r=>r[1])
 const kept=path=>rules.filter(([r])=>r.test(path)).map(r=>r[1])
 for(const p of ['/','/world.mjs','/sky.css','/sw.js','/privacy.html'])assert.deepEqual(kept(p),['no-cache'],p)
 for(const p of ['/assets/nunito.ttf','/vendor/qrcode.js','/stickers/p06_01.webp']){assert.equal(kept(p).length,1,p);assert.match(kept(p)[0],/max-age=\d{6,}/)}
})
test('Swept snow makes a ball, and three balls a snowman, as in the app',async()=>{
 const m=await import('../web/snowman-rules.mjs'),art=await import('../web/snowman-data.mjs'),b=m.rolling()
 // A card 350 wide: 71 columns with a new card's snow.
 for(let x=0;x<71;x++){b.add(.62);b.roll(5)}
 assert.ok(b.r>15&&b.r<24&&b.turn>6,'one card: '+b.r);for(let i=0;i<50;i++)b.add(40);assert.equal(b.r,m.MAX);const crumb=m.rolling();crumb.add(1);assert.ok(!crumb.big)
 let man=[12,26,18].reduce(m.withBall,m.fresh);assert.ok(m.isDone(man));assert.deepEqual(man.balls,[26,18,12]);const r=m.radii(man),h=m.heights(man);assert.ok(r[0]>r[1]&&r[1]>r[2]&&h[0]<h[1]&&h[1]<h[2])
 for(let i=0;i<30;i++)man=m.withBall(man,20);assert.ok(man.balls.length===3&&man.balls.every(x=>x>31.4&&x<=32))
 let men=m.withMan(m.withMan(m.withMan([],'a',40,20,0),'b',90,12,5),'a',200,24,9);assert.deepEqual(men.map(x=>[x.place,x.x,x.balls]),[['a',40,[24,20]],['b',90,[12]]]);assert.deepEqual(men.map(m.isSecret),[false,true]);assert.deepEqual(m.settled(men,13*36e5).map(x=>x.place),['a'])
 for(let i=0;i<20;i++)men=m.withMan(men,'p'+i,50,20,10);assert.equal(men.length,m.MOST);assert.equal(men.at(-1).place,'p19')
 const far=m.flight({x:300,y:200},{x:166,y:700}),near=m.flight({x:300,y:200},{x:300,y:204});assert.deepEqual(far.at(1).map(Math.round),[166,700]);assert.ok(near.ms<far.ms/2)
 assert.deepEqual(Object.keys(art.hats),['none','top_hat','beanie','santa','whity']);assert.deepEqual(Object.values(art.hats).map(x=>x.behind.length+x.front.length),[0,4,5,4,4]);assert.equal(Object.keys(art.scarfs).length,4);assert.ok(Object.values(art.words).every(Boolean))
})
test('Living Sky has the app’s colours, hours and moon',async()=>{
 const sky=await import('../web/sky.mjs')
 const kotlin=readFileSync(new URL('../core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/theme/Sky.kt',import.meta.url),'utf8')
 for(const phase of sky.phases){
  const block=kotlin.slice(kotlin.indexOf('val '+phase+' = SkyColors('));const body=block.slice(0,block.indexOf('\n    )'))
  const app=Object.fromEntries([...body.matchAll(/(\w+) = 0x([0-9A-F]{8})/g)].map(([,k,v])=>[k,'#'+(v.slice(2)+(k==='shadow'?v.slice(0,2):'')).toLowerCase()]))
  app.sunX=parseFloat(/sunX = (-?[\d.]+)f/.exec(body)[1])
  assert.deepEqual(sky.palettes[phase],app,phase)
 }
 assert.deepEqual([0,299,300,480,960,1110,1200].map(sky.phaseAt),['night','night','dawn','day','gold','dusk','night'])
 assert.deepEqual(sky.layers(735),[0,1,0,0,0])
 // Black from ten until the first light.
 assert.deepEqual([735,1199,1200,1260,1320,1439,0,250,275,300].map(sky.deepAt),[0,0,0,.5,1,1,1,1,.5,0])
 // New, first quarter, full: from the almanac for December 2026.
 for(const [at,lit,waxing] of [['2026-12-09T00:51Z',0,null],['2026-12-17T05:42Z',.5,true],['2026-12-24T01:28Z',1,null],['2026-12-30T19:00Z',.5,false]]){
  const m=sky.moonAt(Date.parse(at));assert.ok(Math.abs(m.lit-lit)<.02,at+' '+m.lit);if(waxing!==null)assert.equal(m.waxing,waxing)
 }
})
test('Whity on the web moves, dresses, eats and talks like the phone’s',async()=>{
 const {petData,petModule,pictures,careData,careModule,manData,manModule,contentModule}=await import('./web_pet.mjs'),rules=await import('../web/pet-rules.mjs')
 const bytes=p=>readFileSync(new URL('../'+p,import.meta.url))
 assert.equal(bytes('web/pet-data.mjs').toString(),petModule(petData()),'run node scripts/web_pet.mjs')
 assert.equal(bytes('web/cycle-content.mjs').toString(),contentModule(),'run node scripts/web_pet.mjs')
 assert.equal(bytes('web/snowman-data.mjs').toString(),manModule(manData()),'run node scripts/web_pet.mjs')
 assert.equal(bytes('web/care-data.mjs').toString(),careModule(careData()),'run node scripts/web_pet.mjs')
 for(const [from,to] of pictures)assert.ok(bytes(from).equals(bytes(to)),to+': run node scripts/web_pet.mjs')
 const at=(d,h=12)=>new Date(2026,11,d,h),day1=rules.settle(rules.fresh,at(1))
 assert.deepEqual([day1.streak,day1.treats,day1.mood],[1,3,70])
 // Two points an hour, never under the floor. A new day fills the jar; one missed day is forgiven, two are not.
 let s=rules.settle({...day1,treats:0},at(2));assert.deepEqual([s.streak,s.treats,s.mood,s.news],[2,3,22,'unlocked'])
 assert.equal(rules.settle(s,at(4)).streak,3);assert.equal(rules.settle(s,at(5)).streak,1);assert.equal(rules.settle(s,at(9)).mood,10)
 assert.deepEqual(rules.unlocked(s),['bow']);assert.equal(rules.wear(s,'beanie').outfit,'');s=rules.wear(s,'bow');assert.equal(rules.outfitOn(s,at(2)),'bow');assert.equal(rules.outfitOn(s,at(25)),'santa_hat')
 // The first 20 pets a day lift her mood.
 let p={...day1,mood:0};for(let i=0;i<25;i++)p=rules.pet(p);assert.deepEqual([p.mood,p.petsToday,p.totalPets],[60,25,25])
 assert.equal(rules.feed({...day1,treats:0}),null);assert.deepEqual([rules.feed(day1).treats,rules.feed(day1).mood],[2,88])
 // One treat a day for each kind.
 let e=rules.earn(rules.earn(day1,'message'),'message');assert.deepEqual([e.treats,e.weekly.message,e.news],[4,2,'message'])
 const [thanks,after]=rules.pick(e,at(1));assert.match(thanks,/Thanks for chatting/);assert.equal(after.news,'')
 assert.equal(rules.mayTalk(after,new Date(at(1).getTime()+60000)),false);assert.equal(rules.mayTalk(after,new Date(at(1).getTime()+1800000)),true);assert.equal(rules.mayTalk({...after,roams:false},at(3)),false)
 assert.equal(rules.pick(after,at(24))[0],'It’s Christmas Eve! 🎄');assert.equal(rules.treatOn(at(24)),'cupcake')
 // Her days and outfits come together from two devices, and an old answer takes nothing away.
 let two=rules.join({...rules.fresh,day:100,streak:1,bestStreak:1,asked:''},{day:100,streak:6,best:9,outfit:'flower_crown'})
 assert.deepEqual([two.streak,rules.unlocked(two),two.outfit,two.agreed,two.news],[6,['bow','party_hat','flower_crown'],'flower_crown','flower_crown',''])
 assert.equal(rules.share(two).p_chosen,false);two=rules.wear(two,'bow');assert.deepEqual([rules.share(two).p_outfit,rules.share(two).p_chosen],['bow',true])
 two=rules.join({...two,day:101,streak:7,bestStreak:12,asked:'flower_crown'},{day:100,streak:3,best:3,outfit:''});assert.deepEqual([two.streak,two.bestStreak,two.outfit,rules.share(two).p_chosen],[7,12,'bow',true])
 // The same treat as the phone on an ordinary day: the days since 1970, by four.
 assert.equal(rules.treatOn(at(10)),['cookie','momo','ice_cream','bone'][Math.floor(Date.UTC(2026,11,10)/864e5)%4])
})
test('a night without a moon is black, three nights a month',async()=>{
 const {moonAt,goneAt}=await import('../web/sky.mjs'),dark=[]
 for(let d=1;d<32;d++)if(goneAt(moonAt(Date.UTC(2027,0,d,17,30)).lit,1)>.5)dark.push(d)
 assert.deepEqual(dark,[6,7,8]);assert.equal(goneAt(0,0),0);assert.equal(goneAt(.3,1),0)
})
test('every colour has a partner that reads on it, the same here and on the phone',()=>{
 const css=readFileSync(new URL('../web/sky.css',import.meta.url),'utf8'),kt=readFileSync(new URL('../core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/theme/Palette.kt',import.meta.url),'utf8')
 const lum=h=>{const v=[1,3,5].map(i=>parseInt(h.slice(i,i+2),16)/255).map(x=>x<=.03928?x/12.92:((x+.055)/1.055)**2.4);return .2126*v[0]+.7152*v[1]+.0722*v[2]}
 const ratio=(a,b)=>{const [x,y]=[lum(a),lum(b)].sort((p,q)=>q-p);return (x+.05)/(y+.05)},all=(k)=>[...css.matchAll(new RegExp('--'+k+':(#[0-9a-f]{6})','g'))].map(m=>m[1])
 const names={pink:'Strawberry',butter:'Butter',mint:'Mint',blue:'Cloud',lilac:'Lavender',peach:'Apricot'}
 for(const [k,K] of Object.entries(names)){
  const [day,night]=all(k),[dayInk,nightInk]=all(k+'-ink')
  assert.ok(ratio(day,dayInk)>=4.5&&ratio(night,nightInk)>=4.5,k)
  const row=new RegExp('Partners\\('+K+', 0xFF(\\w{6}), 0xFF(\\w{6})').exec(kt);assert.deepEqual([row[1],row[2]].map(x=>'#'+x.toLowerCase()),[dayInk,night],k+' is the same in the app')
 }
})
test('Android draws its sky with the web’s shaders and garden colours',async()=>{
 const {shaderText,target}=await import('./sky_shaders.mjs'),{greens}=await import('../web/garden.mjs')
 assert.equal(readFileSync(target,'utf8'),shaderText(),'run node scripts/sky_shaders.mjs')
 const kotlin=readFileSync(new URL('../core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/scene/SkyScene.kt',import.meta.url),'utf8')
 const app=[...kotlin.matchAll(/Green\(0x(\w{6}), 0x(\w{6}), 0x(\w{6}), 0x(\w{6}), ([\d.]+)f\)/g)].map(([,...v])=>v.map((x,i)=>i<4?'#'+x.toLowerCase():Number(x)))
 assert.deepEqual(app,['dawn','day','gold','dusk','night'].map(p=>greens[p]))
})
test('all web module imports resolve and required static files are present',()=>{
 const html=read('index.html')
 for (const [,file] of html.matchAll(/(?:src|href)="([^"#]+)"/g)){
  if(!file.startsWith('https:')&&file!=='/')assert.ok(read(file.replace(/^\//,'')).length)
 }
 for(const m of ['api','world','desk','planner','chat','ui','draw','calls','boxes','stickers','chat-art','ink','marks','cycle','photos','presence','backup','drive','restore','transfer','google','whity','walls','sky','garden','voice','install','roll','spill','stick','swipe','trail','pad','pet','pet-rules','pet-data','invite','hold','callview','callstring']){
  const js=read(m+'.mjs')
  for(const [,dep] of js.matchAll(/['"]\.\/([\w.-]+\.mjs)['"]/g))assert.ok(read(dep).length)
  assert.doesNotMatch(js,/service_role|sb_secret_|eval\(/)
 }
})

test('combine copied phone history with new messages once, preserve pins and respect removals',()=>{
 const archive=adapt(Array.from({length:121},(_,i)=>({id:'m'+i,at:1000*i,starred:i===3||i===5})))
 const live=[{id:'m120',at:new Date(120000).toISOString(),content:{text:'from both devices'}}]
 const last=combine(archive,live,[{id:'m5'}])
 assert.equal(last.length,101)
 assert.equal(last[0].id,'m3')
 assert.equal(last[1].id,'m21')
 assert.equal(last.at(-1).content.text,'from both devices')
 assert.equal(new Set(last.map(x=>x.id)).size,last.length)
})
test('independent QR selects the same second protocol as the Android client',async()=>{
 const link=await pairing(true),device=phone(link.qr,'web2')
 assert.equal((await link.open(device.encode({type:'pair',code:'157913'}))).code,'157913')
 const challenge='c'.repeat(64)
 assert.deepEqual(device.decode(await link.seal({type:'seen',challenge})),{type:'seen',challenge})
})

const backupOwner='11111111-1111-4111-8111-111111111111'
const backupPeer='22222222-2222-4222-8222-222222222222'
test('Android Drive manifest checks authentication and ownership before projection',async()=>{
 const {key,blob,manifest}=driveBackup(backupOwner,backupPeer)
 assert.deepEqual(await openManifest(blob,key,backupOwner),manifest)
 await assert.rejects(openManifest(blob,key,backupPeer),/different Meyouww/)
 await assert.rejects(openManifest(blob,driveBackup(backupOwner,backupPeer).key,backupOwner),/verify/)
 blob[30]^=1
 await assert.rejects(openManifest(blob,key,backupOwner),/verify/)
})
test('Drive backup reads the listed copies, also overlapping ones',async t=>{
 const original=globalThis.fetch,signal=new AbortController().signal
 t.after(()=>globalThis.fetch=original)
 const {key,blob,manifest}=driveBackup(backupOwner,backupPeer)
 const file={id:'phone',name:manifestName,size:String(blob.length)},reads=[]
 globalThis.fetch=async url=>{reads.push(new URL(url).pathname);return new Response(blob)}
 const base=files=>backupBase('synthetic',signal,files,key,backupOwner)
 assert.equal(await base([]),null)
 assert.deepEqual(await base([file]),manifest)
 assert.deepEqual(reads,['/drive/v3/files/phone'])
 assert.equal((await base([file,{...file,id:'tablet'}])).messages.length,manifest.messages.length)
 assert.deepEqual(reads.slice(1),['/drive/v3/files/phone','/drive/v3/files/tablet'])
 await assert.rejects(backupBase('synthetic',signal,[file],key,backupPeer),/different Meyouww/)
})
test('Overlapping backups become one with everything in it',()=>{
 const chat=(id,peerId)=>({id,peerId,peerName:peerId}),said=(id,conversationId,more={})=>({id,conversationId,senderId:'me',kind:'text',text:id,...more})
 const phone={owner:'me',conversations:[chat('c1','sam')],messages:[said('a','c1'),said('b','c1'),said('gone','c1',{text:undefined,deleted:true})],members:[{groupId:'g',userId:'me'}]}
 const tablet={owner:'me',conversations:[chat('other','sam'),chat('c2','kim')],messages:[said('b','other',{text:'old'}),said('c','other'),said('d','c2'),said('gone','other'),said('late','other',{text:undefined,deleted:true})],members:[{groupId:'g',userId:'x'},{groupId:'h',userId:'me'}]}
 const all=combineManifests([phone,tablet])
 assert.deepEqual(all.messages.map(m=>m.id+':'+m.conversationId),['a:c1','b:c1','gone:c1','c:c1','d:c2','late:c1'])
 assert.equal(all.messages[1].text,'b');assert.equal(all.messages[2].deleted,true)
 assert.deepEqual(all.conversations.map(c=>c.id),['c1','c2']);assert.deepEqual(all.members.map(g=>g.groupId+g.userId),['gme','hme'])
 const back=combineManifests([tablet,phone]).messages.find(m=>m.id==='gone')
 assert.equal(back.deleted,true);assert.equal('text' in back,false)
 assert.equal(combineManifests([phone]),phone);assert.equal(phone.messages.length,3)
})
test('Drive cleanup preserves all snapshots on concurrent writes or an unconfirmed upload',async t=>{
 const original=globalThis.fetch,signal=new AbortController().signal
 t.after(()=>globalThis.fetch=original)
 const snapshot=id=>({id,name:manifestName}),before=[snapshot('phone')],deleted=[]
 let files
 globalThis.fetch=async (url,opts)=>{
  if(opts.method==='DELETE'){deleted.push(new URL(url).pathname);return new Response(null,{status:204})}
  return Response.json({files})
 }
 const finish=(ids,id='web')=>{
  files=[...ids.map(snapshot),{id:'media',name:'m-picture'}]
  return finishBackup('synthetic',signal,before,{id})
 }
 await assert.rejects(finish(['phone','web','tablet']),/changed/)
 await assert.rejects(finish(['tablet','web']),/changed/)
 await assert.rejects(finish(['web']),/changed/)
 await assert.rejects(finish(['phone','tablet']),/confirm/)
 await assert.rejects(finish(['phone'],'phone'),/confirm/)
 assert.deepEqual(deleted,[])
 await finish(['phone','web'])
 assert.deepEqual(deleted,['/drive/v3/files/phone'])
 // Two that were both read are both replaced: one failed delete must not lock the next backup out.
 before.push(snapshot('tablet'));deleted.length=0
 await finish(['phone','tablet','web'])
 assert.deepEqual(deleted,['/drive/v3/files/phone','/drive/v3/files/tablet'])
})
test('Only latest 100 per current chat, older pins and stars survive Drive restore',()=>{
 const {manifest:m}=driveBackup(backupOwner,backupPeer)
 const group='44444444-4444-4444-8444-444444444444'
 m.conversations.push({id:group,peerId:group})
 const extra={...m.messages[85],conversationId:group,id:'sticker',text:null,sticker:'whity:hi',kind:'sticker',attachment:'attachment-secret'}
 m.messages.push(extra,{...extra,id:'bad"id'},{...extra,id:'blocked',senderId:backupOwner})
 const projected=projectHistory(m,backupOwner,new Set([group,backupPeer]),new Set([backupOwner]))
 assert.deepEqual([...projected.keys()],[backupPeer,group])
 const rows=projected.get(backupPeer)
 assert.equal(rows.length,102)
 assert.deepEqual(rows.slice(0,3).map(r=>r.id),['drive-2','drive-3','drive-23'])
 assert.equal(rows.at(-1).content.text,'From backup 122')
 assert.equal(projected.get(group).length,1)
 assert.equal(projected.get(group)[0].content.sticker,'hi')
 assert.ok(!JSON.stringify(projected.get(group)).includes('attachment-secret'))
 assert.throws(()=>projectHistory(m,backupOwner,new Set()),/no visible messages/)
 const merged=combine(rows,[{id:'drive-122',at:rows.at(-1).at,content:{text:'live'}}],[{id:'drive-3'}])
 assert.equal(merged.length,101)
 assert.equal(merged.at(-1).content.text,'live')
})
test('Drive fetch restricts scope, never follows redirects and rejects oversized responses',async t=>{
 const original=globalThis.fetch
 t.after(()=>globalThis.fetch=original)
 const signal=new AbortController().signal
 globalThis.fetch=async (url,opts)=>{
  assert.equal(opts.redirect,'error')
  assert.equal(opts.credentials,'omit')
  const request=new URL(url)
  assert.equal(request.searchParams.get('spaces'),'appDataFolder')
  return Response.json({files:[{name:'meyouww-chats-v1',id:'file-id',size:String(70*1024*1024)}]})
 }
 await assert.rejects(downloadManifest('synthetic',signal),/too large/)
 globalThis.fetch=async()=>Response.json({files:[]})
 await assert.rejects(downloadManifest('synthetic',signal),/No Meyouww backup/)
})

// Same cases as core/model CycleMathTest, so the phone and the web can't disagree about a date.
import {outlook,periods,history,chance,expected,patterns,signs,pregnancy} from '../web/cycle.mjs'
import * as E from '../web/cycle-engine.mjs'
import {engine} from './cycle_cases.mjs'
const run=(start,n)=>Array.from({length:n},(_,i)=>new Date(Date.parse(start+'T00:00:00Z')+i*864e5).toISOString().slice(0,10))
test('cycles, logs and what they say: the cases the app is checked against',()=>{
 const {cases,weeks,packs}=JSON.parse(readFileSync(new URL('./cycle_cases.json',import.meta.url),'utf8'))
 assert.ok(cases.length>=60&&cases.filter(c=>c.says.ovulationSeen).length>=8&&cases.filter(c=>c.says.learned).length>=25)
 for(const [i,c] of cases.entries()){
  const o=outlook(c.days,...c.setup,c.today,c.logs),h=history(c.days,c.logs,c.today)
  assert.deepEqual({...JSON.parse(JSON.stringify(o)),history:h,signs:signs(h,c.logs,o,c.today),patterns:patterns(c.days,c.logs,o),days:c.says.days.map(({day})=>({day,phase:o.phaseOn(day),expected:o.expectedOn(day),chance:chance(o,day),feels:expected(c.days,c.logs,o,day)}))},c.says,'case '+i)
 }
 for(const {since,today,...w} of weeks)assert.deepEqual(pregnancy(since,today),w)
 // The engine on the same cycles: chances, forecasts, checks, stories, and packs with gaps of every kind.
 for(const [i,c] of cases.entries())assert.deepEqual(engine(c),c.engine,'engine, case '+i)
 for(const {type,start,today,taken,says} of packs){const d=E.methodDay(type,start,today),t=E.trouble(type,start,new Set(taken),today);assert.equal([d.day,d.resting,d.nextRound,d.changeToday,...t?[t.days.join(),t.late,t.week,t.now]:[]].join('|'),says.split('|').slice(0,t?8:4).join('|'))}
 assert.ok(packs.filter(p=>p.says.split('|').length>4).length>=20)
})
test('cycle dates follow the Android calculations',()=>{
 assert.equal(outlook([],28,5,'2026-12-08'),null)
 let o=outlook(run('2026-11-30',5),28,5,'2026-12-08')
 assert.deepEqual([o.learned,o.cycleDays,o.day,o.nextStart,o.nextEnd,o.daysUntil,o.lateBy,o.ovulation,o.fertileFrom,o.phase],
  [false,28,9,'2026-12-28','2027-01-01',20,0,'2026-12-14','2026-12-09','follicular'])
 o=outlook([...run('2026-08-05',5),...run('2026-09-02',5),...run('2026-10-02',6),...run('2026-10-31',5)],35,3,'2026-11-10')
 assert.deepEqual([o.learned,o.recentCycles,o.cycleDays,o.periodDays,o.nextStart],[true,[28,30,29],29,5,'2026-11-29'])
 o=outlook([...run('2026-09-02',5),...run('2026-10-02',5),...run('2026-10-31',5)],27,4,'2026-11-05')
 assert.deepEqual([o.learned,o.cycleDays],[false,27])
 o=outlook(run('2026-11-01',5),28,5,'2026-12-02')
 assert.deepEqual([o.nextStart,o.lateBy,o.phase],['2026-11-29',3,'late'])
 o=outlook(run('2026-12-07',2),28,5,'2026-12-08')
 assert.deepEqual([o.phase,o.day],['period',2])
 assert.deepEqual(periods(['2026-12-01','2026-12-02','2026-12-04','2026-12-20'])[0],{start:'2026-12-01',end:'2026-12-04'})
 assert.deepEqual(outlook([...run('2026-01-01',5),...run('2026-03-12',5),...run('2026-04-09',5)],28,5,'2026-04-20').recentCycles,[28])
 o=outlook(run('2026-11-30',5),29,5,'2026-12-01')
 assert.deepEqual(['2026-11-29','2026-12-04','2026-12-06','2026-12-12','2026-12-20','2026-12-30'].map(o.phaseOn),[null,'period','follicular','fertile','luteal','late'])
 assert.deepEqual(['2026-12-29','2027-01-02','2027-01-03','2027-01-27'].map(o.expectedOn),[true,true,false,true])
})

import {place,hang,segments,packets,validMark,anchored} from '../web/marks.mjs'
test('a drawing keeps its place over a message at any window size',()=>{
 const phone={left:0,width:400,height:800},rows=[{key:'m:a',top:100,height:60},{key:'m:b',top:220,height:40}]
 const drawn=hang({points:[{x:250,y:290},{x:300,y:310}],width:4,color:-4312468},rows,phone)
 // ChatArt.anchored(): y 232 px sits 12 px into the row that starts at 220.
 assert.deepEqual([drawn.anchor,drawn.offset,drawn.rowY,drawn.aspect],['m:b',15,300,2000])
 assert.ok(validMark(drawn))
 assert.deepEqual(place(drawn,drawn.points[0],rows[1],phone),[100,232])
 assert.deepEqual(place(drawn,drawn.points[1],rows[1],phone),[120,248])
 // The same message further down a wide desktop window, on the right-hand side.
 const desk={left:700,width:400,height:600},moved={key:'m:b',top:500,height:40}
 assert.deepEqual(place(drawn,drawn.points[0],moved,desk),[800,512])
 assert.deepEqual(place(drawn,drawn.points[1],moved,desk),[820,528])
 // Marks from v0.30 have only an offset in viewport height.
 const {rowY,aspect,...legacy}=drawn
 assert.deepEqual(place(legacy,legacy.points[0],rows[1],phone),[100,232])
 assert.equal(anchored({marks:[drawn]}),true)
 assert.equal(anchored({marks:[{...drawn,anchor:'22222222-2222-4222-8222-222222222222'}]}),false)
})
test('marks from a wide chat fit a phone and come back where they were',async()=>{
 const {forPhone,across,validMark,validWide,PHONE,NEAR}=await import('../web/marks.mjs')
 const W=1100,at=(x,mine=false,y=100,size=90)=>[{points:[{x:x*1000/W,y:100}],anchor:'m:a',offset:0,rowY:500,aspect:500,sticker:'whity:Hi',stickerSize:size,rotation:0},{xs:[x],top:y,bottom:y,mine}]
 const run=(list,w=W)=>forPhone(list.map(l=>l[0]),list.map(l=>l[1]),w,600)
 for(const mine of [false,true])for(const x of [0,40,150,299,420,550,700,900,1060,1100]){
  const [m]=run([at(x,mine)]);assert.ok(validMark(m)&&validWide(m.wide),x+' '+mine)
  assert.ok(Math.abs(across(m.wide,m.points[0].x,W)-x)<=1.5,'back at '+x)
  const fromSide=mine?W-x:x,phone=m.points[0].x*PHONE/1000,onPhone=mine?PHONE-phone:phone
  if(fromSide>=45&&fromSide<=NEAR)assert.ok(Math.abs(onPhone-fromSide)<1,'the same distance from the message at '+x)
  assert.ok(phone>=44&&phone<=356,'never cut off on a phone: '+phone)
 }
 // Order across the chat survives, so two stickers never swap.
 const xs=[320,480,640,800,1000].map((x,i)=>run([at(x,false,i*300)])[0].points[0].x);assert.deepEqual([...xs].sort((a,b)=>a-b),xs)
 // Another window width: near a message the distance stays, far out it follows the width.
 const near=run([at(120)])[0],far=run([at(1060)])[0];assert.ok(Math.abs(across(near.wide,near.points[0].x,700)-120)<1.5);assert.ok(across(far.wide,far.points[0].x,700)>640)
 // Strokes that touch move as one.
 const line=(a,b,y)=>[{points:[{x:a,y:100},{x:b,y:100}],anchor:'m:a',offset:0,rowY:500,aspect:500},{xs:[a,b],top:y,bottom:y,mine:false}]
 const [p,q]=run([line(600,700,100),line(690,790,105)]);assert.ok(Math.abs((q.points[0].x-p.points[0].x)*PHONE/1000-90)<1.5,'still 90 px apart')
 const [long]=run([line(20,1080,100)]);assert.ok(validMark(long)&&long.points[1].x-long.points[0].x>900);assert.ok(Math.abs(across(long.wide,long.points[1].x,W)-1080)<3)
})
test('long and busy drawings stay inside the limits a phone accepts',()=>{
 const long={points:Array.from({length:500},(_,i)=>({x:i,y:i})),width:3}
 const parts=segments(long)
 assert.deepEqual(parts.map(p=>p.points.length),[192,192,118])
 assert.deepEqual(parts[0].points.at(-1),parts[1].points[0])
 const sent=packets(Array.from({length:30},()=>long))
 assert.deepEqual(sent.map(p=>p.length),[24,6])
 assert.ok(sent.flat().every(validMark))
})

import {mergeBackup,sealBackup} from '../web/backup.mjs'
test('a web backup adds to the phone’s backup and restores with the Android format',async()=>{
 const owner='11111111-1111-4111-8111-111111111111',mira='22222222-2222-4222-8222-222222222222',chat='33333333-3333-4333-8333-333333333333'
 const phoneRow={id:'44444444-4444-4444-8444-444444444444',conversationId:chat,fromMe:true,senderId:owner,kind:'text',text:'From the phone',status:'read',seq:4,sentAt:1000,deleted:false,reactions:'{}',saved:true,somethingNew:7}
 const old={v:1,owner,createdAt:5,conversations:[{id:chat,peerId:mira,peerName:'Mira',lastText:'From the phone',lastKind:'text',lastFromMe:true,lastAt:1000,unread:0,muted:true,nickname:'Mimi'}],messages:[phoneRow,{...phoneRow,id:'gone',senderId:mira,fromMe:false,text:'Take this back'}],members:[{groupId:'g',userId:'u'}]}
 const frozen=JSON.stringify(old),at=new Date(9000).toISOString()
 const marks=[hang({points:[{x:10,y:10}],width:3,color:-4312468},[],{left:0,width:400,height:800})]
 const rows=[
  {id:phoneRow.id,by:owner,at,content:{text:'Changed on web?'},native:true},
  {id:'55555555-5555-4555-8555-555555555555',by:mira,at,seq:5,edited:null,pinned:true,reactions:{[owner]:'❤️'},votes:{},content:{text:'From the web'}},
  {id:'66666666-6666-4666-8666-666666666666',by:owner,at,seq:6,reactions:{},votes:{},content:{photo:'data:image/jpeg;base64,'+Buffer.from('a picture').toString('base64')}},
  {id:'77777777-7777-4777-8777-777777777777',by:owner,at,seq:7,native:true,reactions:{},votes:{},content:{photo:'data:image/jpeg;base64,QUJD',text:'IMG · preview'}},
  {id:'88888888-8888-4888-8888-888888888888',by:mira,at:new Date(9500).toISOString(),seq:8,reactions:{},votes:{},content:{drawing:{marks}}},
  {id:'99999999-9999-4999-8999-999999999999',by:mira,at,seq:9,reactions:{},votes:{[mira]:1},content:{poll:'Where?',options:['Park','Lake']}}]
 const {manifest,files,added}=mergeBackup(old,owner,[{chat,peer:mira,name:'Mira',rows,removed:[{id:'gone',by:mira}]}],10000)
 assert.equal(JSON.stringify(old),frozen,'the phone’s copy is never changed in place')
 assert.equal(added,4)
 assert.deepEqual(manifest.messages[0],phoneRow)
 assert.deepEqual([manifest.messages[1].deleted,manifest.messages[1].text],[true,undefined])
 assert.deepEqual([manifest.conversations.length,manifest.conversations[0].nickname,manifest.conversations[0].muted,manifest.conversations[0].lastKind],[1,'Mimi',true,'chat_art'])
 assert.deepEqual(manifest.members,old.members)
 assert.deepEqual(files.map(f=>[f.name,Buffer.from(f.bytes).toString()]),[['shared-66666666-6666-4666-8666-666666666666.jpeg','a picture']])
 const file=JSON.parse(manifest.messages.find(m=>m.kind==='file').attachment)
 assert.deepEqual([file.local,file.meta.path,file.meta.size],[files[0].name,owner+'/'+chat+'/66666666-6666-4666-8666-666666666666',9])
 // Every field MessageRow has no default for must be there.
 for(const m of manifest.messages)for(const k of ['id','conversationId','fromMe','senderId','kind','status','sentAt','deleted','reactions'])assert.notEqual(m[k],undefined,k)
 // Sealed like MediaCrypto.encrypt: Node opens it with the plain GCM layout, and the web can restore it.
 const key=randomBytes(32),blob=await sealBackup(manifest,key.toString('base64'))
 const open=createDecipheriv('aes-256-gcm',key,blob.subarray(0,12));open.setAuthTag(blob.subarray(-16))
 assert.deepEqual(JSON.parse(Buffer.concat([open.update(blob.subarray(12,-16)),open.final()])),JSON.parse(JSON.stringify(manifest)))
 const back=projectHistory(await openManifest(blob,key.toString('base64'),owner),owner,new Set([mira])).get(mira)
 assert.ok(back.some(m=>m.content.drawing?.marks[0].anchor==='e2ee'))
 assert.deepEqual(back.find(m=>m.content.options).votes,{[mira]:1})
 assert.equal(back.find(m=>m.file).file.local,files[0].name)
 assert.equal(mergeBackup(manifest,owner,[{chat,peer:mira,name:'Mira',rows,removed:[]}]).added,0)
 assert.throws(()=>mergeBackup({...old,owner:mira},owner,[]),/different/)
 const fresh=mergeBackup(null,owner,[{chat,peer:mira,name:'Mira',rows:rows.slice(1,2),removed:[]}]).manifest
 assert.deepEqual(fresh.conversations[0],{id:chat,peerId:mira,peerName:'Mira',lastText:'From the web',lastKind:'text',lastFromMe:false,lastAt:9000,unread:0,muted:false,isGroup:false})
})

test('the string between two callers hangs, swings and carries voices',async()=>{
 const {towards,tremble,points}=await import('../web/callstring.mjs'),a={x:0,y:0},b={x:300,y:0}
 for(const [phase,t] of [['live',1],['ringing',2],['lost',3],['weak',.4]]){
  const p=points(a,b,{t,phase,sag:towards(phase,t),them:.4});assert.ok(Math.hypot(p[0].x,p[0].y)<1e-6&&Math.hypot(p.at(-1).x-300,p.at(-1).y)<1e-6,phase)
 }
 // Tight once connected, loose when the signal is weak, and looser still when it is gone.
 assert.ok(towards('live',1)<towards('ringing',1)&&towards('live',1)<towards('weak',1)&&towards('weak',1)<towards('lost',1))
 assert.equal(tremble('live',1,0,0),0);assert.ok(tremble('live',1,.3,0)>tremble('live',1,.1,0));assert.equal(tremble('ringing',2,0,0),0);assert.ok(tremble('ringing',.5,0,0)>5)
 // Still: nothing trembles, whatever the voices do.
 const flat=points(a,b,{t:1,phase:'live',sag:0,them:1,still:true});assert.ok(flat.every(q=>Math.abs(q.y)<1e-9))
})
