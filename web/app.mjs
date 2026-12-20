import { connect, ChatWindow } from './link.mjs'

const $ = id => document.getElementById(id)
const el = (tag, text, cls) => {
  const node = document.createElement(tag)
  if (text != null) node.textContent = text
  if (cls) node.className = cls
  return node
}
const icon = name => {
  const svg = document.createElementNS('http://www.w3.org/2000/svg','svg')
  const use = document.createElementNS(svg.namespaceURI,'use')
  use.setAttribute('href','#' + name)
  svg.append(use)
  return svg
}
const time = at => new Date(at).toLocaleTimeString([], { hour:'2-digit', minute:'2-digit' })
const day = at => new Date(at).toLocaleDateString([], { day:'numeric', month:'short', year:'numeric' })
const today = at => day(Date.now()) === day(at)
let session, countdown, toast, chats = [], staged = [], active, filter = 'all'
let history = new ChatWindow(), pending, drafts = new Map(), elements = new Map()

function notify(text) {
  clearTimeout(toast)
  $('notice').textContent = text
  $('notice').hidden = false
  toast = setTimeout(() => { $('notice').hidden = true }, 4200)
}

function drawQR(value) {
  const code = window.qrcode(0,'M')
  code.addData(value,'Byte')
  code.make()
  const canvas = $('qr'), count = code.getModuleCount()
  const scale = 8
  canvas.width = canvas.height = (count+10)*scale
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = '#ffffff'
  ctx.fillRect(0,0,canvas.width,canvas.height)
  ctx.fillStyle = '#302338'
  for (let r=0;r<count;r++) for (let c=0;c<count;c++) {
    if (code.isDark(r,c)) ctx.fillRect((c+5)*scale,(r+5)*scale,scale,scale)
  }
  $('qrState').hidden = true
  canvas.hidden = false
}
function status(text) {
  clearInterval(countdown)
  $('qr').hidden = true
  $('qr').width = 440
  $('qrState').textContent = text
  $('qrState').hidden = false
  $('timerText').textContent = 'Refresh code'
}
function chooseFilter(value) {
  filter = value
  for (const btn of $('filters').children) btn.setAttribute('aria-pressed',String(btn.dataset.filter === filter))
  renderChats()
}
function reset(reason) {
  chats = []
  staged = []
  active = pending = null
  history = new ChatWindow()
  drafts.clear()
  elements.clear()
  $('query').value = $('draft').value = ''
  $('draft').disabled = $('sendBtn').disabled = false
  for (const part of ['chats','timeline','person','pinList','notice']) $(part).replaceChildren()
  $('inbox').classList.remove('open')
  $('inbox').hidden = $('thread').hidden = $('notice').hidden = true
  $('login').hidden = $('empty').hidden = false
  $('linkTitle').textContent = 'Link your device'
  $('subtitle').textContent = 'Scan this QR code with your phone.'
  setPins(false)
  showEmoji(false)
  chooseFilter('all')
  status(reason)
  $('regenerate').disabled = false
}
function begin() {
  session?.close()
  reset('Getting your code…')
  $('regenerate').disabled = true
  const next = connect(message => { if (session === next) receive(message) })
  session = next
}
function receive(msg) {
  switch (msg.type) {
    case 'qr': {
      drawQR(msg.value)
      $('regenerate').disabled = false
      const tick = () => {
        const left = Math.max(0,Math.ceil((msg.expires-Date.now())/1000))
        $('timerText').textContent = 'Refresh code · ' + Math.floor(left/60) + ':' + String(left%60).padStart(2,'0')
      }
      tick()
      countdown = setInterval(tick,1000)
      break
    }
    case 'pair':
      $('linkTitle').textContent = 'Check your phone'
      $('subtitle').textContent = 'Do the numbers match?'
      status('If they match, tap Link browser on your phone.')
      $('qrState').prepend(el('b',msg.code))
      $('timerText').textContent = 'Cancel and start over'
      break
    case 'linked':
      status('')
      $('guide').close()
      $('login').hidden = true
      $('inbox').hidden = false
      $('chats').textContent = 'Opening chats…'
      break
    case 'ended':
      reset(msg.reason)
      break
    case 'chats':
      if (msg.rows) staged.push(...msg.rows)
      if (msg.end) {
        chats = staged
        staged = []
        if (active) {
          active = chats.find(chat => chat.id === active.id)
          if (!active) leave()
          else showHeader()
        }
        renderChats()
      }
      break
    case 'messages':
      if (active?.id === msg.id && history.accept(msg)) renderMessages()
      break
    case 'sent':
      if (pending?.id === msg.id) {
        if (!msg.ok) {
          drafts.set(msg.id,pending.text)
          if (active?.id === msg.id) $('draft').value = pending.text
          notify('Could not queue this message. Please try again.')
        }
        pending = null
        $('draft').disabled = $('sendBtn').disabled = false
        if (active?.id === msg.id && matchMedia('(min-width:801px)').matches) $('draft').focus()
      }
      break
    case 'unavailable':
      if (active?.id === msg.id) { leave(); notify('This chat is no longer available.') }
  }
}
function avatar(chat) {
  const initial = Array.from(chat.name.trim())[0]?.toUpperCase() || '♡'
  const color = Array.from(chat.id).reduce((n,c) => n+c.charCodeAt(0),0)%5
  return el('span',initial,'avatar a'+color)
}
function detail(chat,sub) {
  const d = el('div',null,'detail')
  d.append(el('b',chat.name || 'Chat'), el('small',sub))
  return d
}
function renderChats() {
  const box = $('chats'), term = $('query').value.toLocaleLowerCase().trim()
  const list = document.createDocumentFragment()
  for (const c of chats) {
    if (filter === 'unread' && !c.unread || filter === 'groups' && !c.group || !c.name.toLocaleLowerCase().includes(term)) continue
    const btn = el('button',null,'user')
    btn.setAttribute('aria-current',String(c.id === active?.id))
    const meta = el('div',null,'meta')
    if (c.at) meta.append(el('time',today(c.at) ? time(c.at) : day(c.at)))
    if (c.unread) meta.append(el('span',c.unread))
    else if (c.pinned) meta.append(icon('pin'))
    btn.append(avatar(c),detail(c,c.group ? 'Group chat' : 'Personal chat'),meta)
    btn.onclick = () => openChat(c)
    list.append(btn)
  }
  if (!list.childElementCount) list.append(el('p',chats.length ? 'No matching chats.' : 'Start a chat on your phone.','hint'))
  box.replaceChildren(list)
}
function showHeader() {
  $('person').replaceChildren(avatar(active),detail(active,active.group ? 'Group chat' : 'Personal chat'))
}
function clearThread() {
  if (active) drafts.set(active.id,$('draft').value)
  history = new ChatWindow()
  elements.clear()
  $('draft').value = ''
  $('timeline').replaceChildren()
  $('pinList').replaceChildren()
  $('pinsBtn').querySelector('span').textContent = 'Pins'
  showEmoji(false)
  setPins(false)
}
function openChat(chat) {
  if (active?.id === chat.id) return
  clearThread()
  active = chat
  $('inbox').classList.add('open')
  $('empty').hidden = true
  $('thread').hidden = false
  $('draft').value = drafts.get(chat.id) || ''
  $('timeline').append(el('p','Loading from your phone…','hint'))
  showHeader()
  renderChats()
  session.send({type:'open',id:chat.id})
}
function leave() {
  clearThread()
  active = null
  $('inbox').classList.remove('open')
  $('empty').hidden = false
  $('thread').hidden = true
  $('person').replaceChildren()
  renderChats()
  session.send({type:'close'})
}
function setPins(open) {
  $('pins').hidden = !open
  $('pinsBtn').setAttribute('aria-expanded',String(open))
  if (open) $('closePins').focus()
}
function showEmoji(open) {
  $('emojis').hidden = !open
  $('emojiBtn').setAttribute('aria-expanded',String(open))
}
const labels = {sticker:'Sticker',chat_art:'Drawing · View on phone',file:'Attachment · View on phone',poll:'Poll · View on phone',reminder:'Reminder · View on phone'}
const body = m => m.text || labels[m.kind] || 'View on phone'
function bubble(m) {
  const row = el('div',null,'row' + (m.mine ? ' mine' : ''))
  const box = el('div',null,'bubble')
  if (!m.mine && active.group) box.append(el('b',m.author || 'Group member'))
  if (m.kind === 'sticker' && /^whity:(Hi|Love|Burrito|Cheeks|Bear|Cool|Hoodie|Frog|Flowers)$/.test(m.sticker)) {
    const image = el('img')
    image.alt = m.sticker.slice(6)
    image.src = 'assets/whity_' + image.alt.toLowerCase() + '.webp'
    image.width = 155
    box.append(image)
  } else box.append(document.createTextNode(body(m)))
  const meta = [m.saved && 'Saved', m.edited && 'Edited', time(m.at), m.mine && m.status].filter(Boolean)
  box.append(el('small',meta.join(' · ')))
  row.append(box)
  if (m.kind !== 'system') {
    const star = el('button',null,'icon')
    star.append(icon('star'))
    star.setAttribute('aria-pressed',String(m.starred))
    star.title = m.starred ? 'Remove star' : 'Star on my phone'
    star.setAttribute('aria-label',star.title)
    star.onclick = () => session.send({type:'star',id:active.id,target:m.id,starred:!m.starred})
    row.append(star)
  }
  return row
}
function renderMessages() {
  const box = $('timeline'), list = document.createDocumentFragment(), pins = document.createDocumentFragment()
  const bottom = box.scrollHeight - box.scrollTop - box.clientHeight < 90
  const anchor = Array.from(elements.entries()).find(([,node]) => node.getBoundingClientRect().bottom > box.getBoundingClientRect().top)
  const top = anchor?.[1].getBoundingClientRect().top
  elements.clear()
  let previous = null
  for (const m of history.rows) {
    const date = day(m.at)
    if (date !== previous) list.append(el('div',today(m.at) ? 'Today' : date,'day'))
    previous = date
    const row = bubble(m)
    elements.set(m.id,row)
    list.append(row)
    if (m.saved || m.starred) {
      const btn = el('button')
      btn.append(el('small',date+' · '+(m.mine ? 'You' : m.author || active.name)),document.createTextNode(body(m).slice(0,200)))
      btn.onclick = () => {
        setPins(false)
        row.scrollIntoView({block:'center'})
        row.classList.add('flash')
        setTimeout(() => row.classList.remove('flash'),1600)
      }
      pins.prepend(btn)
    }
  }
  if (!history.rows.length) list.append(el('p','No messages on this phone yet.','hint'))
  $('pinsBtn').querySelector('span').textContent = 'Pins' + (pins.childElementCount ? ' · '+pins.childElementCount : '')
  if (!pins.childElementCount) pins.append(el('p','Star a message to keep it here.','hint'))
  $('pinList').replaceChildren(pins)
  box.replaceChildren(list)
  if (bottom || !anchor) box.scrollTop = box.scrollHeight
  else if (elements.has(anchor[0])) box.scrollTop += elements.get(anchor[0]).getBoundingClientRect().top - top
}

$('regenerate').onclick = begin
$('helpBtn').onclick = () => $('guide').showModal()
$('query').oninput = renderChats
for (const btn of $('filters').children) btn.onclick = () => chooseFilter(btn.dataset.filter)
$('backBtn').onclick = leave
$('pinsBtn').onclick = () => setPins($('pins').hidden)
$('closePins').onclick = () => { setPins(false); $('pinsBtn').focus() }
$('emojiBtn').onclick = () => showEmoji($('emojis').hidden)
for (const emoji of ['😊','😂','🥹','🥰','😘','😎','😭','🫶','❤️','💜','✨','👍','🙌','🌷','🐶','🍕']) {
  const btn = el('button',emoji)
  btn.onclick = () => {
    const draft = $('draft')
    if (draft.disabled || draft.value.length + emoji.length > 4000) return
    draft.setRangeText(emoji,draft.selectionStart,draft.selectionEnd,'end')
    draft.focus()
  }
  $('emojis').append(btn)
}
$('draft').onkeydown = event => {
  if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
    event.preventDefault()
    $('composer').requestSubmit()
  }
}
$('composer').onsubmit = event => {
  event.preventDefault()
  const text = $('draft').value.trim()
  if (pending || !active || !text || text.length > 4000) return
  pending = {type:'send',text,id:active.id}
  session.send(pending)
  $('draft').value = ''
  drafts.delete(active.id)
  $('draft').disabled = $('sendBtn').disabled = true
  showEmoji(false)
}
document.addEventListener('keydown',event => {
  if (event.key === 'Escape') { setPins(false); showEmoji(false) }
})
$('logoutBtn').onclick = () => {
  const old = session
  session = null
  old.logout()
  reset('Logged out. Refresh to link again.')
}
window.addEventListener('pagehide',() => {
  session?.close()
  reset('This link has ended.')
})
document.addEventListener('visibilitychange',() => { if (!document.hidden) session?.check() })
begin()
