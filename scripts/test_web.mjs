import test from 'node:test'
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { readFileSync } from 'node:fs'
import {openManifest,projectHistory,downloadManifest} from '../web/drive.mjs'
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
test('all web module imports resolve and required static files are present',()=>{
 const html=read('index.html')
 for (const [,file] of html.matchAll(/(?:src|href)="([^"#]+)"/g)){
  if(!file.startsWith('https:')&&file!=='/')assert.ok(read(file.replace(/^\//,'')).length)
 }
 for(const m of ['api','world','desk','planner','chat','ui','draw','calls','boxes','mascot','drive','restore','transfer','google']){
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
