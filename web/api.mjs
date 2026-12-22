const base='https://zjjhihhttsqpmucgnneh.supabase.co'
const apikey='sb_publishable_gHWA2eGxCgUt8-h_iURBDg_q37dMzef'
export const clientId='687362852032-bo34h2hjpnj12fjudc182dpoiuufsm18.apps.googleusercontent.com'
const key='mw-web-1'
let session, store, refreshing
export const me={}
export const kept=()=>store===localStorage
export const signedInAs=uid=>session?.user?.id===uid&&me.id===uid&&!!uid
export const usesGoogle=()=>session?.user?.app_metadata?.provider==='google'
export const driveHint=()=>session?.user?.email||''
export const hex=a=>Array.from(new Uint8Array(a),x=>x.toString(16).padStart(2,'0')).join('')
async function request(path,body,token,method){
  const headers={apikey}
  if(token) headers.Authorization='Bearer '+token
  const upload=body instanceof Blob
  if(body) headers['Content-Type']=upload?body.type:'application/json'
  const response=await fetch(base+'/'+path,{method:method||(body?'POST':'GET'),headers,body:upload?body:JSON.stringify(body),cache:'no-store'})
  const result=await response.json().catch(()=>null)
  if(!response.ok){
    const error=new Error(result?.msg||result?.message||result?.error_description||'Request failed ('+response.status+')')
    error.status=response.status
    throw error
  }
  return result
}
export const auth=(path,data)=>request('auth/v1/'+path,data)
function save(data,persistent){
  if(!data.access_token||!data.user?.id) throw Error('Sign in again to continue.')
  store=persistent?localStorage:sessionStorage
  if(persistent) sessionStorage.removeItem(key)
  else localStorage.removeItem(key)
  data.expires_at ||= Math.floor(Date.now()/1000)+data.expires_in
  session=data
  store.setItem(key,JSON.stringify(data))
}
export function remember(on){save(session,on)}
export async function login(grant,body,stay){
  save(await auth(grant==='verify'?'verify':'token?grant_type='+grant,body),stay)
  return profile()
}
export async function restore(){
  store=sessionStorage.getItem(key)?sessionStorage:localStorage
  session=JSON.parse(store.getItem(key)||'null')
  if(session) return profile()
}
function refresh(){
  if(!refreshing){
    const go=async()=>{
      const current=JSON.parse(store.getItem(key)||'null')
      if(!current||current.user.id!==session.user.id) throw Error('Session ended. Reload to sign in.')
      if(current.access_token!==session.access_token){session=current;return}
      try{
        const next=await auth('token?grant_type=refresh_token',{refresh_token:session.refresh_token})
        if(store.getItem(key))save(next,kept())
      }catch(e){if([400,401].includes(e.status)){store.removeItem(key);location.reload()}throw e}
    }
    refreshing=(navigator.locks?navigator.locks.request('meyouww-refresh',go):go()).finally(()=>refreshing=null)
  }
  return refreshing
}
export async function api(path,body,method){
  if(!session)throw Error('Sign in to continue.')
  if(session.expires_at*1000<Date.now()+60000)await refresh()
  return request(path,body,session.access_token,method)
}
// Private pictures. Kept apart from request(), which always reads JSON.
export async function binary(path){
  if(!session)throw Error('Sign in to continue.')
  if(session.expires_at*1000<Date.now()+60000)await refresh()
  const response=await fetch(base+'/'+path,{headers:{apikey,Authorization:'Bearer '+session.access_token},cache:'no-store'})
  if(!response.ok)throw Error('Request failed ('+response.status+')')
  return response.blob()
}
export const rpc=(name,body={})=>api('rest/v1/rpc/'+name,body)
export function check(r){
  if(r?.status && !['ok','scheduled','held','success','created','accepted','updated','sent','pending','already_friends','going','declined','cancelled','invited','removed','blocked','unblocked','requested','deleted','marked','shared','saved','enabled','disabled','promoted','ready','claimed'].includes(r.status)) throw Error(String(r.status).replaceAll('_',' '))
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
  const target=store
  target?.removeItem(key)
  session=null
  document.body.replaceChildren()
  try{await Promise.race([request('auth/v1/logout?scope=local',{},token),new Promise(r=>setTimeout(r,2000))])}catch{}finally{location.replace('/')}
}
addEventListener('storage',e=>{if(e.key===key&&session&&kept()&&JSON.parse(e.newValue||'null')?.user?.id!==session.user.id)location.reload()})

export async function claimPhone(ticket,proof,owner,stay){
 const session=await request('functions/v1/web-login',{ticket,proof})
 if(session?.user?.id!==owner)throw Error('The approved account changed. Scan a new code.')
 save(session,stay)
 return profile()
}
