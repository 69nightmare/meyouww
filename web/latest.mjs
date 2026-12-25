// The newest Android version, for every place that offers the download.
const repo='https://github.com/69nightmare/meyouww/releases/'
/** Always the newest file, under a name that never changes. For when GitHub doesn't say which version that is. */
export const newest=repo+'latest/download/meyouww.apk'
export async function latest(){
 try{
  const j=await (await fetch('https://api.github.com/repos/69nightmare/meyouww/releases/latest',{cache:'no-store',signal:AbortSignal.timeout(5000)})).json()
  const file=j.assets?.find(a=>a.name==='meyouww-'+j.tag_name+'.apk')
  if(/^v\d+\.\d+\.\d+$/.test(j.tag_name)&&!j.prerelease&&!j.draft&&file)return {version:j.tag_name.slice(1),size:file.size||0,url:repo+'download/'+j.tag_name+'/meyouww-'+j.tag_name+'.apk'}
 }catch{}
 return {version:'',size:0,url:newest}
}
/** Whether version a ("0.27.2") comes before b. */
export function older(a,b){
 const p=v=>/^v?\d+(\.\d+){0,3}(-|$)/.test(v||'')?v.replace(/^v/,'').split('-')[0].split('.').map(Number):null,x=p(a),y=p(b);if(!x||!y)return false
 for(let i=0;i<Math.max(x.length,y.length);i++)if((x[i]||0)!==(y[i]||0))return (x[i]||0)<(y[i]||0)
 return false
}
