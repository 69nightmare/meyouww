// How far a message of yours has come, as one small lamp: red until it arrives, yellow once it has,
// green when it was read. The server keeps only two times for each person and chat (web_rooms.marks).
const words={sent:'Not delivered yet',delivered:'Delivered',read:'Read'}
/**
 * A message brought back from a copy has what the phone knew then, or '' when nobody can say.
 * `marks`: what the others in the chat have. `answered`: when one of them last wrote here.
 */
export function stateOf(row,marks=[],answered=0){
 const at=Date.parse(row.at),all=Math.max(1,marks[0]?.of||1),have=k=>marks.filter(m=>Date.parse(m[k])>=at).length>=all
 // Whoever answers has seen what came before.
 if(have('read')||all===1&&answered>at)return 'read'
 if(have('delivered'))return 'delivered'
 return row.archive?row.light||'':'sent'
}
/** One lamp: red, yellow or green. Beside your newest message it also says it in a word. */
export const light=(state,said)=>state?'<span class="signal" data-on="'+state+'" '+(said?'':'role="img" aria-label="'+words[state]+'" ')+'title="'+words[state]+'"><i></i>'+(said?'<b>'+words[state]+'</b>':'')+'</span>':''
