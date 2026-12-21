// This is the same public client key shipped in Android. It cannot sign in as a user.
const endpoint = 'wss://zjjhihhttsqpmucgnneh.supabase.co/realtime/v1/websocket?vsn=1.0.0&apikey=sb_publishable_gHWA2eGxCgUt8-h_iURBDg_q37dMzef'
const utf8 = new TextEncoder()
const decode = new TextDecoder('utf-8', { fatal: true })
const b64 = bytes => btoa(String.fromCharCode(...new Uint8Array(bytes)))
const un64 = text => Uint8Array.from(atob(text), c => c.charCodeAt(0))
const curve = { name: 'ECDH', namedCurve: 'P-256' }
function assert(test) { if (!test) throw new Error('Invalid link') }

export async function pairing(full=false) {
  const id = Array.from(crypto.getRandomValues(new Uint8Array(16)), b => b.toString(16).padStart(2,'0')).join('')
  const topic = 'realtime:mw-' + id
  const keys = await crypto.subtle.generateKey(curve, false, ['deriveBits'])
  const pub = b64(await crypto.subtle.exportKey('spki', keys.publicKey))
  const expires = Date.now() + 120000
  let sent = 0, received = 0, key
  const aad = (side,n) => utf8.encode(topic + ':' + side + ':' + n)
  async function open(frame) {
    assert(frame.n === received + 1 && typeof frame.body === 'string' && frame.body.length <= 500000)
    if (!key) {
      const phone = await crypto.subtle.importKey('spki', un64(frame.key), curve, false, [])
      const bits = await crypto.subtle.deriveBits({ name:'ECDH', public:phone }, keys.privateKey, 256)
      const shared = await crypto.subtle.importKey('raw', bits, 'HKDF', false, ['deriveKey'])
      key = await crypto.subtle.deriveKey({
        name:'HKDF', hash:'SHA-256', salt:utf8.encode(topic), info:utf8.encode(full?'meyouww-web-v2':'meyouww-web-v1')
      }, shared, { name:'AES-GCM', length:256 }, false, ['encrypt','decrypt'])
    }
    const iv = un64(frame.iv)
    assert(iv.length === 12)
    const data = await crypto.subtle.decrypt({ name:'AES-GCM', iv, additionalData:aad('phone',frame.n) },key,un64(frame.body))
    received++
    return JSON.parse(decode.decode(data))
  }
  async function seal(message) {
    const n = ++sent, iv = crypto.getRandomValues(new Uint8Array(12))
    const data = await crypto.subtle.encrypt({ name:'AES-GCM', iv, additionalData:aad('web',n) },key,utf8.encode(JSON.stringify(message)))
    return { n, iv:b64(iv), body:b64(data) }
  }
  return { topic, expires, qr:['meyouww',full?'web2':'web1',id,expires,pub].join(':'), open, seal }
}

export function connect(onEvent,challenge=null) {
  let socket, pair, timer, ref = 0, phase = 'connecting'
  let inbound = Promise.resolve(), outbound = Promise.resolve()
  let lastContact = 0, deadline = 0, lastPing = 0
  function stop(reason) {
    if (phase === 'closed') return
    phase = 'closed'
    clearInterval(timer)
    socket?.close()
    pair = null
    if (reason) onEvent({ type:'ended', reason })
  }
  const lost = () => stop(phase === 'connecting' ? 'Cannot reach Meyouww. Check your connection.' : 'Link closed. Scan a fresh code to reconnect.')
  function push(event,payload,topic=pair.topic) {
    assert(socket.readyState === WebSocket.OPEN)
    socket.send(JSON.stringify({ topic, event, payload, ref:String(++ref), join_ref:'1' }))
  }
  function send(message) {
    outbound = outbound.then(async () => {
      if (phase === 'closed') return
      const payload = await pair.seal(message)
      if (phase !== 'closed') push('broadcast',{ type:'broadcast', event:'web', payload })
    }).catch(lost)
    return outbound
  }
  async function process(text) {
    if (phase === 'closed') return
    assert(typeof text === 'string' && text.length <= 510000)
    const frame = JSON.parse(text)
    if (frame.event === 'phx_reply') {
      assert(frame.payload.status === 'ok')
      if (phase === 'connecting' && frame.ref === '1') {
        phase = 'scan'
        onEvent({ type:'qr', value:pair.qr, expires:pair.expires })
      }
      return
    }
    assert(frame.event === 'broadcast' && frame.topic === pair.topic && frame.payload.event === 'phone')
    const msg = await pair.open(frame.payload.payload)
    if (phase === 'closed') return
    lastContact = Date.now()
    if (msg.type === 'bye') return stop('Disconnected from phone.')
    if (phase !== 'linked') assert(Date.now() < pair.expires)
    if (phase === 'scan' && msg.type === 'pair' && /^[0-9]{6}$/.test(msg.code)) {
      phase = 'confirm'
      await send(challenge?{type:'seen',challenge}:{type:'seen'})
      if (phase !== 'closed') onEvent(msg)
    } else if (phase === 'confirm' && msg.type === 'linked') {
      phase = 'linked'
      deadline = lastContact + 3600000
      await onEvent(msg)
    } else {
      assert(phase === 'linked' && ['chats','messages','pong','sent','unavailable'].includes(msg.type))
      if (msg.type !== 'pong') await onEvent(msg)
    }
  }
  function tick() {
    const now = Date.now()
    if (phase === 'closed') return
    if (phase === 'connecting' && now > deadline) return lost()
    if (phase === 'linked') {
      if (now > deadline || now - lastContact > 40000) return lost()
    } else if (now >= pair.expires) return stop('Code expired. Refresh to get a new one.')
    if (phase !== 'connecting' && now - lastPing > 12000) {
      lastPing = now
      try { push('heartbeat',{},'phoenix') } catch { return lost() }
      if (phase === 'linked') send({type:'ping'})
    }
  }
  pairing(!!challenge).then(created => {
    if (phase === 'closed') return
    pair = created
    deadline = Date.now() + 13000
    lastPing = Date.now()
    socket = new WebSocket(endpoint)
    socket.onopen = () => {
      if (phase !== 'closed') push('phx_join',{ config:{ broadcast:{ack:false,self:false},presence:{enabled:false},private:false } })
    }
    socket.onmessage = event => { inbound = inbound.then(() => process(event.data)).catch(lost) }
    socket.onclose = socket.onerror = lost
    timer = setInterval(tick,1000)
  }).catch(() => stop('Open Meyouww over HTTPS in a modern browser.'))
  return {
    send(message) { if (phase === 'linked') return send(message) },
    close() { stop() },
    async logout() {
      if (phase === 'linked' || phase === 'confirm') await send({type:'bye'})
      stop()
    },
    check:tick
  }
}

// A window is replaced atomically. Only changed rows cross the connection on subsequent updates.
export class ChatWindow {
  rows = []
  pending = new Map()
  order = []
  accept(chunk) {
    for (const row of chunk.rows || []) this.pending.set(row.id,row)
    if (chunk.order) this.order.push(...chunk.order)
    if (!chunk.end) return false
    const rows = new Map(this.rows.map(row => [row.id,row]))
    for (const [id,row] of this.pending) rows.set(id,row)
    const ids = [...new Set(this.order)]
    this.rows = ids.map(id => rows.get(id)).filter((row,i) => {
      assert(row)
      return i >= ids.length - 100 || row.saved || row.starred
    })
    this.pending.clear()
    this.order = []
    return true
  }
}
