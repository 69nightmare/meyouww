// How far a message of yours has come, as the app's tiny traffic light: red until it arrives, yellow once it has,
// green when it was read. The server keeps only two times for each person and chat (web_rooms.marks).
const SINCE=Date.parse('2026-12-25T00:00:00Z')
const words={sent:'Not delivered yet',delivered:'Delivered',read:'Read'}
/**
 * '' when nobody can say: a copy of what the phone sent, or a message from before there were lights.
 * `marks`: what the others in the chat have. `answered`: when one of them last wrote here.
 */
export function stateOf(row,marks=[],answered=0){
 const at=Date.parse(row.at),all=Math.max(1,marks[0]?.of||1),have=k=>marks.filter(m=>Date.parse(m[k])>=at).length>=all
 // Whoever answers has seen what came before.
 if(have('read')||all===1&&answered>at)return 'read'
 if(have('delivered'))return 'delivered'
 return row.native||row.archive||!(at>=SINCE)?'':'sent'
}
export const light=state=>state?'<span class="signal" data-on="'+state+'" role="img" aria-label="'+words[state]+'" title="'+words[state]+'"><i></i><i></i><i></i></span>':''
