// The phone names stickers after WhitySticker in Whity.kt ("MoodWave"). Picture files use p06_01.
// Messages carry the phone's name, so both apps show the same Whity. scripts/test_web.mjs compares the lists.
const core={Hi:'hi',Love:'love',LoveYou:'love_you',Sleepy:'sleepy',Bear:'bear',Pat:'pat',Confused:'confused',Cool:'cool',Peek:'peek',Frog:'frog',NotToday:'not_today',Wink:'wink',Burrito:'burrito',Cheeks:'cheeks',Flowers:'flowers',Butterfly:'butterfly',Hoodie:'hoodie',Tired:'tired',Teddy:'teddy'}
const packs=`MoodWave MoodCozy MoodLaughing MoodNapping MoodSillyWink MoodSmug MoodShocked MoodGrumpy MoodZoomies MoodSmitten LoveHugMe LoveShy LoveBlowingAKiss
LovePillowNap LoveTeddyHug LovePuppyEyes LoveSoHappy LoveChinScratch LoveBlanketBurrito LoveHappyWag OopsFacepalm OopsConfused OopsAwkward OopsCrying
OopsSick OopsDizzy OopsGasp OopsEyeRoll OopsDetective OopsHeartbroken GrrBarking GrrTalkToThePaw GrrBoneGuard GrrSulking GrrScheming GrrSnub GrrHuff
GrrAnnoyed GrrOnGuard GrrSpeechless DayStretch DayTeaTime DaySnack DayMusic Typing DayWaitingAtTheDoor DayBathTime DayWalkies DayThankYou PeekLedge
PartyPartyPopper PartyClapping PartyBirthdayCake PartyJumping PartyChampion PartyConfetti PartyDancing PartyStarGlasses PartyWow PartyKing ReactYes
ReactNo ReactShrug ReactThumbsUp ReactPhoneCall ReactChef ReactSleuth ReactSuperhero ReactFlowerCrown ReactSeen PupCurious PupCurledUp PupHi
PupSurprised PupPleading PupHappy PupBurrito PupRunning PupInLove PupGrumpy SayHi SayBye SayThanks SaySorry SayOkay SayWait SayYes SayNo SayLoveU
SayMissU GreetGM GreetGN GreetOMW GreetWelcome GreetTakeCare GreetCallMe GreetOnIt GreetHBD GreetCongrats GreetGetWellSoon ToonHii ToonYay ToonLoveU
ToonPlease ToonCheeky ToonHaha ToonSleepy ToonWhat ToonHmph ToonOkayy ToonHiGM ToonHiGN ToonHiHello ToonHiByee ToonHiWelcome ToonHiThanks
ToonHiTakeCare ToonHiOMW ToonHiWait ToonHiIAmHere ToonLoveMissU ToonLoveHug ToonLoveMwah ToonLoveBestie ToonLoveCuddle ToonLoveLoveYa ToonLoveNeedU
ToonLoveIAmHere ToonLoveProudOfU ToonLoveBlush ToonSassReally ToonSassHmm ToonSassBruh ToonSassDead ToonSassHehe ToonSassSpillTea ToonSassOMG
ToonSassYikes ToonSassSus ToonSassNoooo ToonPartyWoohoo ToonPartyClapClap ToonPartyHBD ToonPartyLetsGo ToonPartyWinner ToonPartySlay ToonPartyCongrats
ToonPartyDance ToonPartyWow ToonPartyYouDidIt ToonGrrNo ToonGrrStop ToonGrrUgh ToonGrrMine ToonGrrWhatever ToonGrrMeh ToonGrrGoAway ToonGrrWatching
ToonGrrNuhUh ToonGrrTch DesiAyega DesiAyegaTohModiHi DesiModiModi DesiAbkiBaar400Par DesiModiHaiTohMumkinHai DesiKyaTakleefHai DesiHappyKusurimas
DesiJaiDiwali`.split(/\s+/)
// The owner's later packs, of any size: [pack, names].
const later=[[23,`PhoneTyping PhoneHasi PhoneShock PhoneRona PhonePyaar PhoneGussa PhoneHmm PhoneCool PhoneShaitani PhonePeek PhoneGoodMorningJi PhoneRaatKe3Baje
PhoneRasteMeinHoon PhoneMummyMissedCalls PhoneReplyKaWait PhoneSeenKarkeIgnore PhoneAwaazNahiAaRahi PhoneMirrorSelfie PhoneHahaha PhoneSePyaar
PhoneBattery1Percent`],
 [24,`MemeNamaste MemeChaiTime MemeChappalAaRahiHai MemeSabMohMayaHai MemeBhaiSwag MemeThakurWhity MemeHappyHoli MemeKuchTohGadbadHai MemeYeDukhKaahe
MemeHeyBhagwan MemePaisaHiPaisa MemeSamosaLove MemeNazarNaLage MemeMujheKyaPata MemeLookingLikeAWow MemeTensionMatLe`]].map(([p,l])=>[p,l.split(/\s+/)])
const two=n=>String(n).padStart(2,'0')
/** Phone name → picture. Ten to a pack, from pack 6. */
export const album=new Map([...Object.entries(core),...packs.map((n,i)=>[n,'p'+two(6+Math.floor(i/10))+'_'+two(i%10+1)]),
 ...later.flatMap(([p,l])=>l.map((n,i)=>[n,'p'+p+'_'+two(i+1)]))])
/** The ones that move by themselves. */
export const live=new Set(['p23_01','p23_02','p23_06','p23_10','p24_03'])
const names=new Map([...album].map(([name,file])=>[file,name]))
const bare=s=>String(s??'').replace(/^whity[:_]/,'')
/** The picture for a sticker under either name. Undefined if this version doesn't know it. */
export const pictureOf=s=>{const n=bare(s);return album.get(n)||(names.has(n)?n:undefined)}
/** The name every phone knows. */
export const phoneName=s=>{const n=bare(s);return names.get(n)||n}

/** The packs, in the phone's order: [title, pictures]. */
const titles=['Classic', 'Moods', 'Love', 'Oops', 'Grumpy', 'Daily', 'Party', 'Reactions', 'Puppy', 'Words', 'Greetings', 'Toon', 'Toon hello', 'Toon love', 'Toon sass', 'Toon party', 'Toon grumpy', 'Desi & festive', 'On the phone', 'Desi memes']
const files=[...album.values()],classic=Object.keys(core).length
export const sets=titles.map((title,i)=>[title,i?files.filter(f=>f.startsWith('p'+two(i+5)+'_')):files.slice(0,classic)])
