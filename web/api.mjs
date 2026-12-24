const base='https://zjjhihhttsqpmucgnneh.supabase.co'
const apikey='sb_publishable_gHWA2eGxCgUt8-h_iURBDg_q37dMzef'
export const clientId='687362852032-bo34h2hjpnj12fjudc182dpoiuufsm18.apps.googleusercontent.com'
const key='mw-web-1'
let session, refreshing
// One sign-in serves every tab. With "Stay signed in" off it ends with the browser: a cookie that
// holds no account data disappears then, and a sign-in found without it is thrown away.
const brief='mw-brief',open='mw_open=1'
const mark=()=>{document.cookie=open+'; path=/; SameSite=Strict'+(location.protocol==='https:'?'; Secure':'');try{sessionStorage.setItem(brief,'1')}catch{}}
const still=()=>document.cookie.split('; ').includes(open)||sessionStorage.getItem(brief)==='1'
function forget(){localStorage.removeItem(key);localStorage.removeItem(brief);sessionStorage.removeItem(key);sessionStorage.removeItem(brief)}
export const me={}
/** Installed as an app: its own window, without the browser around it. */
export const installed=()=>navigator.standalone===true||matchMedia('(display-mode:standalone),(display-mode:fullscreen),(display-mode:minimal-ui)').matches
export const kept=()=>localStorage.getItem(brief)!=='1'
export const signedInAs=uid=>session?.user?.id===uid&&me.id===uid&&!!uid
export const driveHint=()=>session?.user?.email||''
export const hex=a=>Array.from(new Uint8Array(a),x=>x.toString(16).padStart(2,'0')).join('')
// Nothing waits for ever: a request that gets no answer ends, and says so. Pictures get longer.
async function limited(ms,signal,work){
  const stop=new AbortController(),end=()=>stop.abort(signal?.reason),timer=setTimeout(()=>stop.abort(new DOMException('late','TimeoutError')),ms)
  if(signal?.aborted)end();else signal?.addEventListener('abort',end,{once:true})
  try{return await work(stop.signal)}
  catch(e){if(stop.signal.aborted&&!signal?.aborted)throw Object.assign(Error('That took too long. Check your connection and try again.'),{slow:true});throw e}
  finally{clearTimeout(timer);signal?.removeEventListener('abort',end)}
}
async function request(path,body,token,method,signal){return limited(body instanceof Blob?120000:20000,signal,s=>ask(path,body,token,method,s))}
async function ask(path,body,token,method,signal){
  const headers={apikey}
  if(token) headers.Authorization='Bearer '+token
  const upload=body instanceof Blob
  if(body) headers['Content-Type']=upload?body.type:'application/json'
  const response=await fetch(base+'/'+path,{method:method||(body?'POST':'GET'),headers,body:upload?body:JSON.stringify(body),cache:'no-store',signal})
  const result=await response.json().catch(()=>null)
  if(!response.ok){
    const error=new Error(result?.msg||result?.message||result?.error_description||'Request failed ('+response.status+')')
    error.status=response.status;error.code=result?.error_code||result?.code
    throw error
  }
  return result
}
export const auth=(path,data)=>request('auth/v1/'+path,data)
function save(data,persistent){
  persistent||=installed()
  if(!data.access_token||!data.user?.id) throw Error('Sign in again to continue.')
  if(persistent)localStorage.removeItem(brief)
  else{mark();localStorage.setItem(brief,'1')}
  data.expires_at ||= Math.floor(Date.now()/1000)+data.expires_in
  session=data
  localStorage.setItem(key,JSON.stringify(data))
}
export function remember(on){save(session,on)}
export async function login(grant,body,stay){
  save(await auth(grant==='verify'?'verify':'token?grant_type='+grant,body),stay)
  return profile()
}
/** This browser holds a sign-in, whether or not the server answers right now. */
export const hasSession=()=>!!localStorage.getItem(key)
export async function restore(){
  // Earlier versions kept a brief sign-in inside one tab.
  const tab=sessionStorage.getItem(key)
  if(tab){sessionStorage.removeItem(key);if(!localStorage.getItem(key)){mark();localStorage.setItem(brief,'1');localStorage.setItem(key,tab)}}
  if(localStorage.getItem(brief)==='1'&&!installed()){if(still())mark();else forget()}
  session=JSON.parse(localStorage.getItem(key)||'null')
  // An app on the home screen has no "browser closed": it stays signed in.
  if(session&&installed())localStorage.removeItem(brief)
  if(session) return profile()
}
const over=new Set(['refresh_token_not_found','refresh_token_already_used','session_not_found','session_expired','user_not_found','user_banned'])
function refresh(){
  if(!refreshing){
    const go=async()=>{
      const current=JSON.parse(localStorage.getItem(key)||'null')
      if(!current||current.user.id!==session.user.id) throw Error('Session ended. Reload to sign in.')
      if(current.access_token!==session.access_token){session=current;return}
      try{
        const next=await auth('token?grant_type=refresh_token',{refresh_token:session.refresh_token})
        if(localStorage.getItem(key))save(next,kept())
      }catch(e){
        // Only the server saying this sign-in is over ends it. A bad connection or a busy server doesn't.
        const now=JSON.parse(localStorage.getItem(key)||'null')
        if(now&&now.refresh_token!==session.refresh_token&&now.user.id===session.user.id){session=now;return}
        if(over.has(e.code)||(e.status===400&&!e.code&&/refresh token/i.test(e.message))){forget();location.reload()}
        throw e
      }
    }
    refreshing=(navigator.locks?navigator.locks.request('meyouww-refresh',go):go()).finally(()=>refreshing=null)
  }
  return refreshing
}
export async function api(path,body,method,signal){
  if(!session)throw Error('Sign in to continue.')
  if(session.expires_at*1000<Date.now()+60000)await refresh()
  try{return await request(path,body,session.access_token,method,signal)}catch(e){
    // Signed out from the phone or another browser: leave here as well.
    if(e.message==='session ended'){forget();session=null;document.body.replaceChildren();location.replace('/')}
    throw e
  }
}
// Private pictures. Kept apart from request(), which always reads JSON.
export async function binary(path){
  if(!session)throw Error('Sign in to continue.')
  if(session.expires_at*1000<Date.now()+60000)await refresh()
  return limited(60000,undefined,async signal=>{
    const response=await fetch(base+'/'+path,{headers:{apikey,Authorization:'Bearer '+session.access_token},cache:'no-store',signal})
    if(!response.ok)throw Error('Request failed ('+response.status+')')
    return response.blob()
  })
}
export const rpc=(name,body={},signal)=>api('rest/v1/rpc/'+name,body,undefined,signal)
export function check(r){
  if(r?.status && !['ok','added','scheduled','held','success','created','accepted','updated','sent','pending','already_friends','going','declined','cancelled','invited','removed','blocked','unblocked','requested','deleted','marked','shared','saved','enabled','disabled','promoted','ready','claimed'].includes(r.status)) throw Error(String(r.status).replaceAll('_',' '))
  return r
}
export const run=async(name,body)=>check(await rpc(name,body))
export async function profile(){
  const rows=await api('rest/v1/profiles?select=id,display_name,username,is_adult,gender,avatar_path&id=eq.'+session.user.id)
  if(!rows?.[0])throw Error('Could not read your profile. Try again in a moment.')
  return Object.assign(me,rows[0])
}
export async function logout(){
  const token=session?.access_token
  forget()
  session=null
  document.body.replaceChildren()
  try{await Promise.race([request('auth/v1/logout?scope=local',{},token),new Promise(r=>setTimeout(r,2000))])}catch{}finally{location.replace('/')}
}
// Signing in or out anywhere is signing in or out everywhere in this browser.
addEventListener('storage',e=>{
  if(e.key!==key&&e.key!==null)return
  const next=JSON.parse(localStorage.getItem(key)||'null')
  if(next?.user?.id!==session?.user?.id)location.reload()
  else if(next)session=next
})

export async function claimPhone(ticket,proof,owner,stay){
 const session=await request('functions/v1/web-login',{ticket,proof})
 if(session?.user?.id!==owner)throw Error('The approved account changed. Scan a new code.')
 save(session,stay)
 return profile()
}
