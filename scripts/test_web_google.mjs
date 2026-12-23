// Google's button only takes clicks while all of it can be seen: it watches itself with an IntersectionObserver that
// tracks visibility. This frame stands in for it, from another site, with the same check. No account is used.
import assert from 'node:assert/strict'
import {chromium} from 'playwright'
const shots=process.env.SHOTS,b=await chromium.launch({channel:process.env.TEST_BROWSER||'chrome'})
const frame=`<!doctype html><style>body{margin:0}button{display:block;margin:2px 10px;width:calc(100% - 20px);height:40px;border:1px solid #dadce0;border-radius:20px;background:#fff;font:500 14px sans-serif}</style><button>Continue with Google</button><script>
let seen=null;new IntersectionObserver(e=>{const c=e.at(-1);seen=c.isVisible&&c.isIntersecting;parent.postMessage({seen},'*')},{threshold:1,delay:100,trackVisibility:true}).observe(document.querySelector('button'))
document.querySelector('button').onclick=()=>parent.postMessage({clicked:seen},'*')<\/script>`.replace('<\\/','</')
const library=`window.said=[];addEventListener('message',e=>said.push(e.data));window.google={accounts:{id:{initialize(){},renderButton(el,o){window.asked=o;el.innerHTML='<div><iframe src="https://button.example/" style="display:block;border:0;width:'+(o.width+20)+'px;height:44px;margin:-2px -10px"></iframe></div>'}}}}`
try{
 for(const [width,height,sky,file] of [[393,852,'day','index.html'],[393,852,'night','index.html'],[1280,860,'gold','index.html'],[393,852,'dusk','phone.html']]){
  const c=await b.newContext({viewport:{width,height}}),p=await c.newPage();p.setDefaultTimeout(9000)
  await p.addInitScript(s=>{localStorage['mw-sky']=s},sky)
  await c.route('https://accounts.google.com/**',r=>r.fulfill({contentType:'application/javascript',body:library}))
  await c.route('https://button.example/**',r=>r.fulfill({contentType:'text/html',body:frame}))
  await p.goto('http://127.0.0.1:4173/index.html');await p.waitForSelector('#splash',{state:'detached'});await p.waitForSelector('#google iframe')
  await p.waitForFunction(()=>said.some(m=>m.seen===true)).catch(async()=>{throw Error('Google can’t see its button: '+sky+' '+JSON.stringify(await p.evaluate(()=>said)))})
  // The ribbon behind the mouse is over the page while it moves, and must not hide it either.
  const box=await p.locator('#google iframe').boundingBox();for(let i=0;i<12;i++)await p.mouse.move(box.x+20+i*20,box.y+box.height/2)
  await p.waitForTimeout(350);await p.mouse.click(box.x+box.width/2,box.y+box.height/2);await p.waitForFunction(()=>said.some(m=>'clicked' in m))
  assert.equal(await p.evaluate(()=>said.find(m=>'clicked' in m).clicked),true,'a click while it is in plain sight')
  const pill=await p.locator('#google').boundingBox();assert.ok(Math.abs(pill.width-12-await p.evaluate(()=>asked.width))<1&&pill.height===52,JSON.stringify(pill))
  if(shots)await p.locator('.entry').screenshot({path:shots+'/google-'+sky+'.png'})
  await c.close()
 }
 console.log('Google’s button is in plain sight and takes clicks')
}finally{await b.close()}
