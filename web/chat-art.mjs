// The Living Sky icons, copied from the app (core/designsystem SkyIcons.kt): 2 px round lines on a 24 px grid.
const paths={
 "home": "M4 11.5 12 5l8 6.5V19a1 1 0 0 1-1 1h-4.5v-5h-5v5H5a1 1 0 0 1-1-1z",
 "chat": "M5 6h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-7l-5 4v-4H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z",
 "calendar": "M7 5h10a3 3 0 0 1 3 3v9a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3v-9a3 3 0 0 1 3 -3zM4 10h16M9 3v4M15 3v4",
 "draw": "M4 20l1.2-4.6L15.5 5.1a2 2 0 0 1 2.8 0l.6.6a2 2 0 0 1 0 2.8L8.6 18.8z",
 "people": "M5.5 9a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0M2.5 19c.6-3 2.9-4.6 6.5-4.6s5.9 1.6 6.5 4.6M16 5.6a3.5 3.5 0 0 1 0 6.8M18.5 14.8c1.7.6 2.7 2 3 4.2",
 "calls": "M4 3h4l2 5-3 2c2 4 3 5 7 7l2-3 5 2v4c-1 2-6 1-10-2S1 8 4 3z",
 "video": "M5 6h9a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V8a2 2 0 0 1 2 -2zM16 10l5-3v10l-5-3",
 "flip": "M4 11a8 8 0 0 1 15-3M19 4v5h-5M20 13a8 8 0 0 1-15 3M5 20v-5h5",
 "alarms": "M5 13a7 7 0 1 0 14 0a7 7 0 1 0 -14 0M12 9.5V13l2.5 2M5 4 3 6M19 4l2 2",
 "inbox": "M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20a2 2 0 0 0 4 0",
 "sticker": "M5 4h14a1 1 0 0 1 1 1v9l-6 6H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM14 20v-5a1 1 0 0 1 1-1h5",
 "send": "M4 12 20 4l-5 16-3-7z",
 "qr": "M5 4h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1zM15 4h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1zM5 14h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1zM14 14h2v2h-2zM18 18h2v2h-2zM18 14h2M14 18v2",
 "search": "M5 11a6 6 0 1 0 12 0a6 6 0 1 0 -12 0M20 20l-4.5-4.5",
 "pin": "M9 4h6l-1 6 3 3H7l3-3zM12 13v7",
 "play": "M8 5.5v13l10.5-6.5z",
 "pause": "M9 6v12M15 6v12",
 "mic": "M12 3h0a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-0a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3zM6 11a6 6 0 0 0 12 0M12 17v4",
 "more": "M4 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0M18 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
 "plus": "M12 5v14M5 12h14",
 "back": "M15 5l-7 7 7 7",
 "next": "M9 5l7 7-7 7",
 "close": "M6 6l12 12M18 6 6 18",
 "trash": "M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13",
 "clock": "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M12 7.5V12l3 2",
 "check": "M5 12.5l4.5 4.5L19 7.5",
 "personAdd": "M6 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M3 20c.7-3.6 3.4-5.5 7-5.5s6.3 1.9 7 5.5M19 7v6M16 10h6",
 "hearts": "M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.2a4.3 4.3 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z",
 "theme": "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3 7 7M17 17l1.7 1.7M5.3 18.7 7 17M17 7l1.7-1.7",
 "motion": "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z",
 "mute": "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM6 11a6 6 0 0 0 12 0M12 17v4M4 4l16 16",
 "sound": "M4 10v4h4l5 4V6L8 10zM16 9q3 3 0 6M19 6q6 6 0 12",
 "eraser": "M4 15l9-9a2 2 0 0 1 2.8 0l3.2 3.2a2 2 0 0 1 0 2.8L12 19H7zM9 10l6 6M12 19h8",
 "lock": "M7.5 11h9a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1 -2.5 2.5h-9a2.5 2.5 0 0 1 -2.5 -2.5v-4a2.5 2.5 0 0 1 2.5 -2.5zM8 11V8a4 4 0 0 1 8 0v3",
 "photo": "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-8a3 3 0 0 1 3 -3zM3 16l5-5 4 4 3-3 6 6M15.5 9.5h.01",
 "phone": "M9.5 2h5a2.5 2.5 0 0 1 2.5 2.5v15a2.5 2.5 0 0 1 -2.5 2.5h-5a2.5 2.5 0 0 1 -2.5 -2.5v-15a2.5 2.5 0 0 1 2.5 -2.5zM11 18h2",
 "smile": "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M9 14.5c.9 1 1.9 1.5 3 1.5s2.1-.5 3-1.5M9 10h.01M15 10h.01",
 "spark": "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z",
 "down": "M6 9l6 6 6-6",
 "up": "M6 15l6-6 6 6",
 "signout": "M10 4H6a1 1 0 0 0-1 1v14a1 1 0 0 0 1 1h4M14 8l4 4-4 4M18 12H9",
 "cloud": "M7 18a4.5 4.5 0 0 1-.6-9A6 6 0 0 1 18 10.5a3.8 3.8 0 0 1-.5 7.5z",
 "wallpaper": "M8.5 3h7a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1 -2.5 2.5h-7a2.5 2.5 0 0 1 -2.5 -2.5v-13a2.5 2.5 0 0 1 2.5 -2.5zM6 15l3.5-3.5 3 3 2-2L18 16",
 "group": "M4 9a3 3 0 1 0 6 0a3 3 0 1 0 -6 0M1.5 19c.5-2.8 2.6-4.3 5.5-4.3s5 1.5 5.5 4.3M12.3 6.3a3 3 0 0 1 0 5.4M14.5 14.9c1.8.5 3 1.9 3.4 4.1M19 2.5v5M16.5 5h5",
 "shield": "M12 3l7 3v6c0 4.5-3 7.6-7 9-4-1.4-7-4.5-7-9V6z",
 "moon": "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z",
 "undo": "M9 7 4 12l5 5M4 12h10a5 5 0 0 1 0 10h-2",
 "info": "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0M12 11v6M12 7.5h.01",
 "scroll": "M12 3v18M8 7l4-4 4 4M8 17l4 4 4-4",
 "vibrate": "M10 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-4a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2zM4 9v6M20 9v6",
 "bars": "M6 20V11M12 20V4M18 20v-6",
 "cycle": "M12 3.5s6.5 6.5 6.5 11a6.5 6.5 0 0 1-13 0c0-4.5 6.5-11 6.5-11z",
 "share": "M12 15V3M8 7l4-4 4 4M7 11H6a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-6a2 2 0 0 0-2-2h-1",
 "download": "M12 4v11M8 11l4 4 4-4M5 16v2a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-2",
 "soundOff": "M4 10v4h4l5 4V6L8 10zM17 9.5l4 5M21 9.5l-4 5",
 "camoff": "M5 6h9a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM16 10l5-3v10l-5-3M3 3l18 18",
 "end": "M3 14.5c-.6-2.2 0-4 1.800-5 4.600-2.600 9.800-2.600 14.400 0 1.800 1 2.400 2.800 1.800 5l-4.200.8-1.300-3.300c-2.300-.7-4.700-.7-7 0l-1.300 3.300z",
 "settings": "M9 8a3 3 0 1 0 6 0a3 3 0 1 0-6 0M5 20c.7-4 3.300-6 7-6s6.300 2 7 6"
}
export const glyph=n=>Object.hasOwn(paths,n)?'<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="'+paths[n]+'"/></svg>':''
/** The six pastels, in the app's order. A person keeps the colour of their relationship. */
export const tones=['pink','butter','mint','blue','lilac','peach']
const levels={partner:'pink',best_friend:'lilac',friend:'mint'}
export function toneOf(person){
 if(levels[person?.level])return levels[person.level]
 let n=0
 for(const c of String(person?.id||person?.username||person?.name||''))n=(n*31+c.codePointAt(0))>>>0
 return tones[n%6]
}
