let loading
export function loadGoogle(){
 if(globalThis.google?.accounts)return Promise.resolve()
 if(!loading)loading=new Promise((ok,no)=>{
  const script=document.createElement('script')
  script.src='https://accounts.google.com/gsi/client'
  script.onload=ok
  script.onerror=()=>{script.remove();loading=null;no(new Error('Google couldn’t load.'))}
  document.head.append(script)
 })
 return loading
}
