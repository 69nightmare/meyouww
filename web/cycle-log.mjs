// What can be written down for a day, and the words around it. Made by scripts/cycle_words.py together with the app's
// CycleWordRes.kt and its strings, so both say the same. Change it there.
/** [field, title, only one of them, [[word, name, picture], ...]] */
export const groups=[["flow","Flow",true,[["spotting","Spotting","🌸"],["light","Light","💧"],["medium","Medium","🩸"],["heavy","Heavy","🌊"]]],["symptoms","Symptoms",false,[["fine","Everything’s fine","👌"],["cramps","Cramps","😖"],["headache","Headache","🤕"],["backache","Backache","🦴"],["tender_breasts","Tender breasts","💗"],["bloating","Bloating","🎈"],["acne","Acne","🔴"],["tired","Tired","🥱"],["nausea","Nausea","🤢"],["cravings","Cravings","🍫"],["poor_sleep","Poor sleep","🌙"],["dizzy","Dizzy","💫"],["hot_flushes","Hot flushes","🔥"],["constipation","Constipation","🐢"],["diarrhoea","Diarrhoea","🚽"],["pelvic_pain","Pelvic pain","⚡"],["joint_pain","Joint pain","🦵"],["night_sweats","Night sweats","💦"],["swollen_legs","Swollen legs","🦶"],["heartburn","Heartburn","🌶️"],["itching","Itching","🐜"],["dry","Dryness","🏜️"]]],["feelings","Mood",false,[["calm","Calm","😌"],["happy","Happy","😊"],["energetic","Energetic","⚡"],["playful","Playful","😜"],["loved","Loved","🥰"],["sad","Sad","😢"],["anxious","Anxious","😟"],["irritable","Irritable","😤"],["mood_swings","Mood swings","🎭"],["low_energy","Low energy","🔋"],["foggy","Foggy","🌫️"],["confident","Confident","🦁"],["angry","Angry","😠"],["lonely","Lonely","🥺"],["numb","Numb","😶"]]],["discharge","Discharge",true,[["none","None","🚫"],["sticky","Sticky","🍯"],["creamy","Creamy","🥛"],["watery","Watery","💦"],["egg_white","Like egg white","🥚"],["unusual","Unusual","❗"]]],["sex","Sex and desire",false,[["none","No sex","🌿"],["protected","Protected","🛡️"],["unprotected","Unprotected","❤️"],["high_drive","High desire","💋"],["low_drive","Low desire","🧊"]]],["ovulation","Ovulation test",true,[["positive","Positive","➕"],["negative","Negative","➖"]]],["pregnancy","Pregnancy test",true,[["positive","Positive","➕"],["faint","Faint line","〰️"],["negative","Negative","➖"]]],["activity","Movement",false,[["rest","Rest day","🛋️"],["walk","Walk","🚶"],["yoga","Yoga","🧘"],["gym","Gym","🏋️"],["run","Run","🏃"],["dance","Dance","💃"],["swim","Swim","🏊"],["cycling","Cycling","🚴"]]],["life","Also today",false,[["travel","Travel","✈️"],["stress","Stress","😵"],["ill","Ill","🤒"],["alcohol","Alcohol","🍷"],["meditation","Meditation","🕯️"],["smoking","Smoking","🚬"],["late_night","Late night","🌃"]]]]
export const tips={
 "period": [
  "A warm water bottle on your belly often eases cramps.",
  "Iron leaves with the blood. Lentils, spinach and dates bring some back.",
  "Gentle movement can help more than lying still, if you feel up to it."
 ],
 "follicular": [
  "Oestrogen is climbing. Many people feel clearer and stronger now.",
  "A good few days to start something new or plan a day out.",
  "Skin is often at its calmest around now."
 ],
 "fertile": [
  "Discharge that is clear and stretches like egg white is a sign that ovulation is near.",
  "Desire often peaks around now.",
  "A slight ache on one side can be ovulation itself."
 ],
 "luteal": [
  "Progesterone makes many people sleepier. An earlier night helps.",
  "Cravings are common now. Regular meals keep them smaller.",
  "Sore breasts or a puffy belly usually ease once the period starts."
 ],
 "late": [
  "Stress, travel, illness or losing sleep can all push a period back.",
  "If there is any chance of pregnancy, a test is reliable from the day the period was due.",
  "One late period is common. If it keeps happening, ask a doctor."
 ]
}
export const signWords={
 "short": [
  "Short cycles",
  "Two or more of your last cycles were under 24 days."
 ],
 "long": [
  "Long cycles",
  "Two or more of your last cycles were over 38 days."
 ],
 "varied": [
  "Cycles that change a lot",
  "Your last cycles differ by more than 9 days."
 ],
 "long_period": [
  "Long periods",
  "Two or more of your last periods went past 8 days."
 ],
 "spotting": [
  "Bleeding between periods",
  "You noted spotting between periods three times or more in 3 months."
 ],
 "late": [
  "A late period",
  "Your period is a week or more past its day."
 ]
}
/** Week: about as big as. */
export const sizes={"4":["a poppy seed","🌱"],"5":["a sesame seed","🌱"],"6":["a lentil","🌱"],"7":["a blueberry","🔵"],"8":["a kidney bean","🌰"],"9":["a grape","🍇"],"10":["a date","🌴"],"11":["a fig","🟣"],"12":["a lime","🍋"],"13":["a pea pod","🌿"],"14":["a lemon","🍋"],"15":["an apple","🍎"],"16":["an avocado","🥑"],"17":["a pear","🍐"],"18":["a bell pepper","🌶️"],"19":["a mango","🥭"],"20":["a banana","🍌"],"21":["a carrot","🥕"],"22":["a small papaya","🧡"],"23":["a grapefruit","🍊"],"24":["a corn cob","🌽"],"25":["a cauliflower","🥦"],"26":["a lettuce","🥬"],"27":["a cabbage","🥬"],"28":["an aubergine","🍆"],"29":["a butternut squash","🎃"],"30":["a big cucumber","🥒"],"31":["a coconut","🥥"],"32":["a big bunch of bananas","🍌"],"33":["a pineapple","🍍"],"34":["a muskmelon","🍈"],"35":["a honeydew melon","🍈"],"36":["a big papaya","🧡"],"37":["a bunch of spinach","🥬"],"38":["a long leek","🥬"],"39":["a small watermelon","🍉"],"40":["a pumpkin","🎃"]}
export const trimesters=[
 "Tiredness and nausea are common now. Folic acid matters most in these weeks: ask a doctor about it.",
 "Many people feel better in these months. The first movements usually come between weeks 16 and 24.",
 "Rest when you can, and get to know the signs of labour. If the baby moves less than usual, call your doctor the same day."
]
export const nameOf=(field,word)=>groups.find(g=>g[0]===field)?.[3].find(w=>w[0]===word)?.[1]||word
export const pictureOf=(field,word)=>groups.find(g=>g[0]===field)?.[3].find(w=>w[0]===word)?.[2]||''
