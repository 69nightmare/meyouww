"""The words of the cycle diary, for the app and the website: python3 scripts/cycle_words.py after a change."""
import json, re
from pathlib import Path
R=str(Path(__file__).resolve().parents[1])+'/'
G=[('flow','Flow',[('spotting','Spotting','🌸'),('light','Light','💧'),('medium','Medium','🩸'),('heavy','Heavy','🌊')]),
('symptoms','Symptoms',[('fine','Everything’s fine','👌'),('cramps','Cramps','😖'),('headache','Headache','🤕'),('backache','Backache','🦴'),('tender_breasts','Tender breasts','💗'),('bloating','Bloating','🎈'),('acne','Acne','🔴'),('tired','Tired','🥱'),('nausea','Nausea','🤢'),('cravings','Cravings','🍫'),('poor_sleep','Poor sleep','🌙'),('dizzy','Dizzy','💫'),('hot_flushes','Hot flushes','🔥'),('constipation','Constipation','🐢'),('diarrhoea','Diarrhoea','🚽'),('pelvic_pain','Pelvic pain','⚡'),('joint_pain','Joint pain','🦵'),('night_sweats','Night sweats','💦'),('swollen_legs','Swollen legs','🦶'),('heartburn','Heartburn','🌶️'),('itching','Itching','🐜'),('dry','Dryness','🏜️')]),
('feelings','Mood',[('calm','Calm','😌'),('happy','Happy','😊'),('energetic','Energetic','⚡'),('playful','Playful','😜'),('loved','Loved','🥰'),('sad','Sad','😢'),('anxious','Anxious','😟'),('irritable','Irritable','😤'),('mood_swings','Mood swings','🎭'),('low_energy','Low energy','🔋'),('foggy','Foggy','🌫️'),('confident','Confident','🦁'),('angry','Angry','😠'),('lonely','Lonely','🥺'),('numb','Numb','😶')]),
('discharge','Discharge',[('none','None','🚫'),('sticky','Sticky','🍯'),('creamy','Creamy','🥛'),('watery','Watery','💦'),('egg_white','Like egg white','🥚'),('unusual','Unusual','❗')]),
('sex','Sex and desire',[('none','No sex','🌿'),('protected','Protected','🛡️'),('unprotected','Unprotected','❤️'),('high_drive','High desire','💋'),('low_drive','Low desire','🧊')]),
('ovulation','Ovulation test',[('positive','Positive','➕'),('negative','Negative','➖')]),
('pregnancy','Pregnancy test',[('positive','Positive','➕'),('faint','Faint line','〰️'),('negative','Negative','➖')]),
('activity','Movement',[('rest','Rest day','🛋️'),('walk','Walk','🚶'),('yoga','Yoga','🧘'),('gym','Gym','🏋️'),('run','Run','🏃'),('dance','Dance','💃'),('swim','Swim','🏊'),('cycling','Cycling','🚴')]),
('life','Also today',[('travel','Travel','✈️'),('stress','Stress','😵'),('ill','Ill','🤒'),('alcohol','Alcohol','🍷'),('meditation','Meditation','🕯️'),('smoking','Smoking','🚬'),('late_night','Late night','🌃')])]
one={'flow','discharge','ovulation','pregnancy'}
# tips: [phase or goal] -> lines, written for this app. General, never a diagnosis.
T={'period':['A warm water bottle on your belly often eases cramps.','Iron leaves with the blood. Lentils, spinach and dates bring some back.','Gentle movement can help more than lying still, if you feel up to it.'],
'follicular':['Oestrogen is climbing. Many people feel clearer and stronger now.','A good few days to start something new or plan a day out.','Skin is often at its calmest around now.'],
'fertile':['Discharge that is clear and stretches like egg white is a sign that ovulation is near.','Desire often peaks around now.','A slight ache on one side can be ovulation itself.'],
'luteal':['Progesterone makes many people sleepier. An earlier night helps.','Cravings are common now. Regular meals keep them smaller.','Sore breasts or a puffy belly usually ease once the period starts.'],
'late':['Stress, travel, illness or losing sleep can all push a period back.','If there is any chance of pregnancy, a test is reliable from the day the period was due.','One late period is common. If it keeps happening, ask a doctor.']}
S={'short':('Short cycles','Two or more of your last cycles were under 24 days.'),'long':('Long cycles','Two or more of your last cycles were over 38 days.'),'varied':('Cycles that change a lot','Your last cycles differ by more than 9 days.'),'long_period':('Long periods','Two or more of your last periods went past 8 days.'),'spotting':('Bleeding between periods','You noted spotting between periods three times or more in 3 months.'),'late':('A late period','Your period is a week or more past its day.')}
W={4:('a poppy seed','🌱'),5:('a sesame seed','🌱'),6:('a lentil','🌱'),7:('a blueberry','🔵'),8:('a kidney bean','🌰'),9:('a grape','🍇'),10:('a date','🌴'),11:('a fig','🟣'),12:('a lime','🍋'),13:('a pea pod','🌿'),14:('a lemon','🍋'),15:('an apple','🍎'),16:('an avocado','🥑'),17:('a pear','🍐'),18:('a bell pepper','🌶️'),19:('a mango','🥭'),20:('a banana','🍌'),21:('a carrot','🥕'),22:('a small papaya','🧡'),23:('a grapefruit','🍊'),24:('a corn cob','🌽'),25:('a cauliflower','🥦'),26:('a lettuce','🥬'),27:('a cabbage','🥬'),28:('an aubergine','🍆'),29:('a butternut squash','🎃'),30:('a big cucumber','🥒'),31:('a coconut','🥥'),32:('a big bunch of bananas','🍌'),33:('a pineapple','🍍'),34:('a muskmelon','🍈'),35:('a honeydew melon','🍈'),36:('a big papaya','🧡'),37:('a bunch of spinach','🥬'),38:('a long leek','🥬'),39:('a small watermelon','🍉'),40:('a pumpkin','🎃')}
B={1:'Tiredness and nausea are common now. Folic acid matters most in these weeks: ask a doctor about it.',2:'Many people feel better in these months. The first movements usually come between weeks 16 and 24.',3:'Rest when you can, and get to know the signs of labour. If the baby moves less than usual, call your doctor the same day.'}
q=lambda s:json.dumps(s,ensure_ascii=False)
js='''// What can be written down for a day, and the words around it. Made by scripts/cycle_words.py together with the app's
// CycleWordRes.kt and its strings, so both say the same. Change it there.
/** [field, title, only one of them, [[word, name, picture], ...]] */
export const groups='''+json.dumps([[k,t,k in one,[list(x) for x in w]] for k,t,w in G],ensure_ascii=False,separators=(',',':')).replace('],["','],\n ["',0)+'''
export const tips='''+json.dumps(T,ensure_ascii=False,indent=1)+'''
export const signWords='''+json.dumps({k:list(v) for k,v in S.items()},ensure_ascii=False,indent=1)+'''
/** Week: about as big as. */
export const sizes='''+json.dumps({str(k):list(v) for k,v in W.items()},ensure_ascii=False,separators=(',',':'))+'''
export const trimesters='''+json.dumps([B[1],B[2],B[3]],ensure_ascii=False,indent=1)+'''
export const nameOf=(field,word)=>groups.find(g=>g[0]===field)?.[3].find(w=>w[0]===word)?.[1]||word
export const pictureOf=(field,word)=>groups.find(g=>g[0]===field)?.[3].find(w=>w[0]===word)?.[2]||''
'''
open(R+'web/cycle-log.mjs','w').write(js)
x=lambda s:s.replace('&','&amp;').replace('’',"\\'").replace("'","\\'") if False else s.replace('&','&amp;').replace("'","\\'")
xml=['    <!-- The cycle diary (scripts/cycle_words.py) -->'];kt=[];res={}
for k,t,w in G:
    xml.append(f'    <string name="cw_{k}">{x(t)}</string>')
    for a,n,e in w: xml.append(f'    <string name="cw_{k}_{a}">{x(n)}</string>')
for p,l in T.items():
    for i,s in enumerate(l): xml.append(f'    <string name="cw_tip_{p}_{i}">{x(s)}</string>')
for k,(t,b) in S.items(): xml+= [f'    <string name="cw_sign_{k}">{x(t)}</string>',f'    <string name="cw_sign_{k}_body">{x(b)}</string>']
for k,(n,e) in W.items(): xml.append(f'    <string name="cw_week_{k}">{x(n)}</string>')
for k,b in B.items(): xml.append(f'    <string name="cw_trimester_{k}">{x(b)}</string>')
xml.append('    <!-- end of the cycle diary -->')
f=R+'feature/cycle/src/main/res/values/strings.xml';s=open(f).read()
s=re.sub(r'    <!-- The cycle diary.*?<!-- end of the cycle diary -->\n','',s,flags=re.S).replace('</resources>','\n'.join(xml)+'\n</resources>');open(f,'w').write(s)
k=['package com.meyouww.feature.cycle','','import com.meyouww.core.model.CyclePhase','import com.meyouww.core.model.CycleSign','','/** One thing she can write down: its word on the server, its name and its picture. */','internal class LogWord(val word: String, val name: Int, val picture: String)','','/** A row of the log: [one] when only one of them can be true. */','internal data class LogGroup(val field: String, val title: Int, val one: Boolean, val words: List<LogWord>)','','/** Made by scripts/cycle_words.py together with web/cycle-log.mjs. Change it there. */','internal object CycleWordRes {','    val groups = listOf(']
for g,t,w in G:
    k.append(f'        LogGroup("{g}", R.string.cw_{g}, {str(g in one).lower()}, listOf(')
    for a,n,e in w: k.append(f'            LogWord("{a}", R.string.cw_{g}_{a}, "{e}"),')
    k.append('        )),')
k+=['    )','','    fun word(field: String, word: String): LogWord? = groups.first { it.field == field }.words.firstOrNull { it.word == word }','','    /** A symptom or a mood: the two that patterns look at. */','    fun felt(word: String): LogWord? = word("symptoms", word) ?: word("feelings", word)','','    val tips = mapOf(']
for p,l in T.items(): k.append(f'        CyclePhase.{p.capitalize()} to listOf('+', '.join(f'R.string.cw_tip_{p}_{i}' for i in range(len(l)))+'),')
k+=['    )','    val signs = mapOf(']
for a in S: k.append('        CycleSign.'+''.join(q2.capitalize() for q2 in a.split('_'))+f' to (R.string.cw_sign_{a} to R.string.cw_sign_{a}_body),')
k+=['    )','','    /** About how big the baby is in each week. */','    val sizes = mapOf(']
for a,(n,e) in W.items(): k.append(f'        {a} to (R.string.cw_week_{a} to "{e}"),')
k+=['    )','    val trimesters = listOf(R.string.cw_trimester_1, R.string.cw_trimester_2, R.string.cw_trimester_3)','}','']
open(R+'feature/cycle/src/main/kotlin/com/meyouww/feature/cycle/CycleWordRes.kt','w').write('\n'.join(k))
