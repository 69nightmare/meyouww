import test from 'node:test'
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { readFileSync } from 'node:fs'
import { generateKeyPairSync, diffieHellman, createPublicKey, createCipheriv, createDecipheriv, hkdfSync, randomBytes } from 'node:crypto'
import { ChatWindow, pairing, connect } from '../web/link.mjs'

const read = file => readFileSync(new URL('../web/' + file, import.meta.url), 'utf8')
const qrcode = createRequire(import.meta.url)('../web/vendor/qrcode.js')

test('static page references local assets and has matching controls', () => {
  const html = read('phone.html')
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

function phone(qr) {
  const [app,version,id,expiry,key] = qr.split(':')
  assert.equal(app,'meyouww')
  assert.equal(version,'web1')
  assert.ok(expiry > Date.now() && expiry <= Date.now()+120000)
  const topic = 'realtime:mw-'+id
  const {publicKey,privateKey} = generateKeyPairSync('ec',{namedCurve:'prime256v1'})
  const secret = diffieHellman({privateKey, publicKey:createPublicKey({key:Buffer.from(key,'base64'),format:'der',type:'spki'})})
  const aes = hkdfSync('sha256',secret,topic,'meyouww-web-v1',32)
  let n=0
  return {
    encode(message) {
      const iv = randomBytes(12)
      const cipher = createCipheriv('aes-256-gcm',aes,iv)
      cipher.setAAD(Buffer.from(topic+':phone:'+(++n)))
      const body = Buffer.concat([cipher.update(JSON.stringify(message)),cipher.final(),cipher.getAuthTag()])
      return {n,iv:iv.toString('base64'),body:body.toString('base64'),key:publicKey.export({type:'spki',format:'der'}).toString('base64')}
    },
    decode(frame) {
      const data = Buffer.from(frame.body,'base64')
      const c = createDecipheriv('aes-256-gcm',aes,Buffer.from(frame.iv,'base64'))
      c.setAAD(Buffer.from(topic+':web:'+frame.n))
      c.setAuthTag(data.subarray(-16))
      return JSON.parse(Buffer.concat([c.update(data.subarray(0,-16)),c.final()]).toString())
    }
  }
}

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
 for(const m of ['api','world','desk','planner','chat','ui','draw','calls','boxes','mascot']){
  const js=read(m+'.mjs')
  for(const [,dep] of js.matchAll(/['"]\.\/([\w.-]+\.mjs)['"]/g))assert.ok(read(dep).length)
  assert.doesNotMatch(js,/service_role|sb_secret_|eval\(/)
 }
})
