import {latest} from './latest.mjs'
const file=document.querySelector('#file'),{version,size,url}=await latest()
file.href=url
if(version){file.textContent='Download Meyouww '+version;document.querySelector('#which').textContent='Version '+version+(size?' · '+Math.round(size/1e6)+' MB':'')+' · for Android 9 or later'}
