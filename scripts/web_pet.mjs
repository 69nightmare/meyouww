// Copies the phone's Whity to the web: how her head moves, her festivals, her lines and her pictures.
// Run it again after scripts/whity_reactions.py, a new year of holidays or new lines: node scripts/web_pet.mjs
// scripts/test_web.mjs fails while the two differ.
import {readFileSync,writeFileSync,copyFileSync,mkdirSync} from 'node:fs'
import {fileURLToPath} from 'node:url'
const root=new URL('../',import.meta.url),read=p=>readFileSync(new URL(p,root),'utf8')
const pets='core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/pet/',res='core/designsystem/src/main/res/'
const cycle='feature/cycle/src/main/res/'
export const reactions=['watch','tap','pet','treat','dizzy','sleepy','love']
const outfits=['bow','party_hat','flower_crown','cool_shades','beanie','santa_hat','diyas','holi','kite'],treats=['cookie','momo','ice_cream','bone','laddoo','gujiya','cupcake']
/** Whity's pictures in the stories and courses about her cycle. */
const storyArt=(({stories,journeys})=>[...new Set([...stories,...journeys].map(x=>x.art))])(JSON.parse(read('feature/cycle/src/main/assets/cycle/content.json')))
/** [from, to] for every picture. */
export const pictures=[
 ...reactions.flatMap(r=>[[res+'raw/whity_react_'+r+'.webp','web/assets/pet/'+r+'.webp'],[res+'drawable-nodpi/whity_react_'+r+'_still.webp','web/assets/pet/'+r+'_still.webp']]),
 ...outfits.map(o=>[res+'drawable-nodpi/whity_outfit_'+o+'.webp','web/assets/pet/wear_'+o+'.webp']),
 ...treats.map(t=>[res+'drawable-nodpi/whity_treat_'+t+'.webp','web/assets/pet/treat_'+t+'.webp']),
 ...storyArt.filter(n=>!/_treat_|_react_/.test(n)).map(n=>[res+'drawable-nodpi/'+n+'.webp','web/assets/'+n+'.webp'])
]
const snake=s=>s.replace(/([a-z])([A-Z])/g,'$1_$2').toLowerCase()
/** How long an animated WebP plays, from its own frame headers. */
function length(file){
 const b=readFileSync(new URL(file,root));let at=12,ms=0
 while(at+8<=b.length){const kind=b.toString('latin1',at,at+4),size=b.readUInt32LE(at+4);if(kind==='ANMF')ms+=b.readUIntLE(at+8+12,3);at+=8+size+(size&1)}
 return ms
}
export function petData(){
 const kotlin=read(pets+'WhityTracks.kt'),tracks={}
 for(const [,name,body] of kotlin.matchAll(/val (\w+) = floatArrayOf\(([\s\S]*?)\n    \)/g))tracks[name.toLowerCase()]=[...body.matchAll(/-?[\d.]+(?=f)/g)].map(m=>Number(m[0]))
 const known=new Map([...read(pets+'WhityTalk.kt').matchAll(/WhityFestival\("([^"]+)", "([^"]+)"([^)]*)\),/g)].map(([,name,greeting,rest])=>[name,[greeting.replace(/'/g,'’'),snake(/WhityOutfit\.(\w+)/.exec(rest)?.[1]||''),snake(/WhityTreat\.(\w+)/.exec(rest)?.[1]||'')]]))
 const days=[...read('core/model/src/main/kotlin/com/meyouww/core/model/IndianHolidays.kt').matchAll(/day\((\d+), (\d+), (\d+), "([^"]+)"(, gazetted = false)?\)/g)].map(([,y,m,d,name,less])=>({key:[y,m.padStart(2,'0'),d.padStart(2,'0')].join('-'),name,less:!!less}))
 const festivals={}
 for(const d of [...days.filter(d=>!d.less),...days.filter(d=>d.less)])if(known.has(d.name))festivals[d.key]??=known.get(d.name)
 const text=read(res+'values/strings.xml'),facts=[.../<string-array name="whity_facts">([\s\S]*?)<\/string-array>/.exec(text)[1].matchAll(/<item>(.*?)<\/item>/g)].map(m=>m[1].replace(/\\'/g,'’'))
 return {tracks,festivals:Object.fromEntries(Object.entries(festivals).sort()),facts,lasts:Object.fromEntries(reactions.map(r=>[r,length(res+'raw/whity_react_'+r+'.webp')]))}
}
export const petModule=d=>'// Made by scripts/web_pet.mjs from the Android app. Run it again instead of editing this file.\n'+
 '/** Frame by frame: how long it shows, then width, height, across, down and turn. treat_path: across, down and size of the treat. */\nexport const tracks='+JSON.stringify(d.tracks)+'\n'+
 '/** Day: [wish, outfit, treat]. */\nexport const festivals='+JSON.stringify(d.festivals,null,1)+'\n'+
 'export const facts='+JSON.stringify(d.facts,null,1)+'\n'+
 '/** How long each reaction plays, in ms. */\nexport const lasts='+JSON.stringify(d.lasts)+'\n'
const plain=s=>s.replace(/\\'/g,'’').replace(/&amp;/g,'&'),list=(text,name)=>[...new RegExp('<string-array name="'+name+'">([\\s\\S]*?)</string-array>').exec(text)[1].matchAll(/<item>(.*?)<\/item>/g)].map(m=>plain(m[1]))
/** What she says on period days, when she shares her own treats. */
export function careData(){
 const text=read(cycle+'values/strings.xml'),one=n=>plain(new RegExp('<string name="'+n+'">(.*?)</string>').exec(text)[1])
 return {days:[1,2,3].map(n=>list(text,'care_day_'+n)),gives:Object.fromEntries(treats.map(t=>[t,list(text,'care_give_'+t)])),tips:list(text,'care_tips'),
  words:Object.fromEntries(['title','offer','empty','take','tip','another','setting','setting_detail'].map(n=>[n,one('care_'+n)])),sweet:list(read(res+'values/strings.xml'),'whity_sweet')}
}
export const careModule=d=>'// Made by scripts/web_pet.mjs from the Android app. Run it again instead of editing this file.\n'+Object.entries(d).map(([k,v])=>'export const '+k+'='+JSON.stringify(v,null,1)+'\n').join('')
/** The snowman's shapes, colours and words. */
export function manData(){
 const kotlin=read('core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/component/SnowmanArt.kt'),text=read(res+'values/strings.xml')
 const colour=h=>{const n=parseInt(h,16)>>>0;return 'rgba('+[(n>>>16)&255,(n>>>8)&255,n&255,+((n>>>24)/255).toFixed(3)].join(',')+')'}
 const pieces=t=>[...t.matchAll(/SnowPiece\("([^"]+)"(?:, 0x(\w+))?(?:, line = 0x(\w+), width = ([\d.]+)f)?\)/g)].map(([,d,fill,line,width])=>[d,fill?colour(fill):'',line?colour(line):'',+(width||0)])
 const one=n=>plain(new RegExp('<string name="'+n+'">(.*?)</string>').exec(text)[1]),art=n=>new RegExp('const val '+n+' = "([^"]+)"').exec(kotlin)[1]
 const hats=Object.fromEntries([...kotlin.slice(kotlin.indexOf('enum class SnowHat'),kotlin.indexOf('enum class SnowScarf')).matchAll(/^    (\w+)\(\n([\s\S]*?)^    \),/gm)].map(([,name,body])=>{
  const [behind,front]=/^\s*emptyList\(\)/.test(body)?[[],pieces(body)]:[pieces(body),[]];return [snake(name),{name:one('snowman_hat_'+snake(name).split('_')[0]),up:+(/up = ([\d.]+)f/.exec(body)?.[1]||0),behind,front}]}))
 return {hats:{none:{name:one('snowman_hat_none'),up:0,behind:[],front:[]},...hats},
  scarfs:Object.fromEntries([...kotlin.matchAll(/^    (Pink|Blue|Green|Yellow)\(0x(\w+), 0x(\w+)\)/gm)].map(([,n,a,b])=>[n.toLowerCase(),[one('snowman_scarf_'+n.toLowerCase()),colour(a),colour(b)]])),
  face:pieces(kotlin.slice(kotlin.indexOf('val face'))),scarf:['SCARF','SCARF_FOLD','SCARF_END','SCARF_FRINGE'].map(art),arms:['ARM_LEFT','ARM_RIGHT'].map(art),
  words:Object.fromEntries(['title','ball','belly','done','more','how','scarf','share','melt'].map(n=>[n,one('snowman_'+n)]))}
}
/** Everything there is to read on the cycle pages. */
export const contentModule=()=>'// Made by scripts/web_pet.mjs from the Android app’s content.json. Run it again instead of editing this file.\nexport default '+JSON.stringify(JSON.parse(read('feature/cycle/src/main/assets/cycle/content.json')))+'\n'
export const manModule=d=>'// Made by scripts/web_pet.mjs from the Android app. Run it again instead of editing this file.\n'+Object.entries(d).map(([k,v])=>'export const '+k+'='+JSON.stringify(v,null,1)+'\n').join('')
if(process.argv[1]===fileURLToPath(import.meta.url)){
 mkdirSync(new URL('web/assets/pet/',root),{recursive:true})
 for(const [from,to] of pictures)copyFileSync(new URL(from,root),new URL(to,root))
 writeFileSync(new URL('web/pet-data.mjs',root),petModule(petData()))
 writeFileSync(new URL('web/care-data.mjs',root),careModule(careData()))
 writeFileSync(new URL('web/snowman-data.mjs',root),manModule(manData()))
 writeFileSync(new URL('web/cycle-content.mjs',root),contentModule())
}
