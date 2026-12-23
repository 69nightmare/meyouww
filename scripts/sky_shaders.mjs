// The Android app draws the same sky as web/garden.mjs, with the same shaders. This copies them over:
// node scripts/sky_shaders.mjs. scripts/test_web.mjs fails while the two differ.
import {writeFileSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
import {programs} from '../web/garden.mjs'
export const target=new URL('../core/designsystem/src/main/res/raw/sky_shaders.txt',import.meta.url)
export const shaderText=()=>Object.entries(programs).map(([name,[vertex,fragment]])=>[['vertex',vertex],['fragment',fragment]].map(([kind,text])=>'//@ '+name+' '+kind+'\n'+text.split('\n').filter(l=>l.trim()&&!/^\s*\/\//.test(l)).join('\n')+'\n').join('')).join('')
if(process.argv[1]===fileURLToPath(import.meta.url))writeFileSync(target,shaderText())
