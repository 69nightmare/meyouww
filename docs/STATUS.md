# Status

_Updated 2 January 2027._

| Phase | Scope | State |
|---|---|---|
| 0 | Decisions, accounts, CI skeleton | **Done.** |
| 1 | Foundation: modules, design system, sign-in, age gate, push registration, channels | **Done**, deployed. |
| 2 | Friends: ID lookup, requests, QR/invite links, relationships, permissions, heart inbox | **Done**, deployed (v0.2.0). |
| 3 | Wallpaper studio and doodle canvas | **Done** (v0.4.0). |
| 4 | Recipient phone preview | **Done** (v0.4.0). |
| 5 | Remote wallpaper delivery (auto / ask, scheduled, Undo, home base) | **Done** (v0.5.0); notification reliability fixes in v0.5.1. |
| 6 | End-to-end encrypted chat (libsignal) with a chat box for doodles, photos and stickers | **Done** (v0.6.0). See `E2EE.md`. |
| 7 | Alarms (shared and personal); shared calendar and reminders | **Done.** Alarms in v0.7.0; calendar on Home, event invitations, reminders and profile pictures in v0.8.0. |
| 8 | Polish and hardening | Not started |
| 9 | Release builds and the reliability report | Not started |

## Known gaps

- Wallpapers and doodles are stored privately (and deleted once delivered) but not end-to-end encrypted, and wallpaper commands are not signed yet.
- Your own second phone gets copies of what you send from v0.45.0 on, sealed with its device key rather than Signal (see `E2EE.md`).
- High frame rates, background ringing and multi-device calls still need testing on physical phones.
- The closed-app device matrix (brief §24.4) has not been run on real phones; no results are claimed.

## v0.51.0: time together with every friend

- One yes per person (`together_everyone`) instead of one for each friend. It switches on that person's side of every friendship, and of new ones (`together_new_friend`). A pair counts only when both sides are on, as before, and no phone looks for its place before its own person said yes.
- Anyone can be left out (`together_set`, `a_off`/`b_off`). Saying yes to everyone again doesn't bring them back. `together_invite` and `together_on` messages are no longer sent; older ones can still be read.
- Asked once for each account on a phone, on Home, after the release notes are closed (`TogetherPrompt`): first what it is for, then Android's two questions. Not on tablets, which mostly stay at home.
- A look sends only the first ten characters of the tags around it, so it stays small with many friends. The server compares the start of a tag, and still takes whole ones from older apps.
- Every table has row level security, also the two that only the server's own functions could reach (`whity`, `rate_limit_counters`). `38_row_security.test.sql` fails if a new table forgets it.
- Pages that rise from below (`RisingSheet`) stay put when a quick swipe reaches their end. Material's sheet took what was left of the swipe and shot up past the status bar.
- Checked for bugs and security: a message that makes no sense, or is thousands of brackets deep, no longer stops a chat on the website (`shaped`) or closes the app at every look (`understood`). `test_web_hostile.mjs` sends hostile names, messages, plans, alarms and diaries through every page; none may become page code.
- Files shared into the app are only taken from a provider, never from a plain path. Requests wait up to five seconds while an expired sign-in is renewed, instead of going out as nobody's.
- Time on calls by month comes from `call_times`: one's own answered calls, in the caller's time zone.

## v0.50.0: a calmer chat, pins for everyone, and black nights

- Only the Living Sky look changes; Crayon and Pastel Whity keep their screens. The website (`web/contact.mjs`, `chat.mjs`, `ink.mjs`, `sky.css`) and the app (`SkyPeople`, `SkyChat`, `SkySheets`, `SkyDraw`, `BondSheet`, `SheetParts`) share one design.
- Pins: `message_pins` keeps which messages are pinned in a chat, at most three, never what they say. It also marks the browsers' own copies, so the website shows the same. The words come from the message on the device; one that isn't there any more is not shown.
- Calls are read from the same history as before (`rememberPastCalls`, `web/contact.mjs`) and put between the messages by their time.
- One time per run of messages from the same person within five minutes (`skyRows`, `follows` in `web/chat.mjs`). A message that didn't go out always says so.
- Colour pairs: every pastel has a partner for its words, and at night the pair turns round (`Palette.pairs`, `--pink-ink` and the others in `sky.css`). `PaletteContrastTest` and `scripts/test_web.mjs` hold them at 4.5:1 and keep both lists equal. Words on a pastel use `SkyInk.onPastel`, never a fixed colour.
- The moon: its shape from the date (Meeus), light that falls in broad shafts, and no light at all around the new moon. Over the list of chats it stands beside the title (`SkyBesideTitle`, `beside` in `web/sky.mjs`).

## v0.49.1: steady filters, and a camera that gives up later

- Seen on a phone: "Camera unavailable. Close other camera apps and retry." over a running camera, with no other app open. The words were never taken back once the camera ran again, and they named a cause nobody had checked.
- `CallMedia.flip` opened the other lens twice, and a tap on Switch meanwhile counted as a broken camera; four of those within 30 seconds switched it off. Taps are ignored while it turns, and the chosen lens stays when the camera is opened again.
- `CameraCare` decides when to try again (six times, about 20 seconds, from the third with WebRTC's plain settings) and `whyStopped` what is said: another app is named only when Android's `AvailabilityCallback` says so.
- Lost while the call isn't on the screen, the camera waits (`CallUi.away`) and comes back with it. More options shows why it last stopped (`CallUi.trouble`).
- The real cause on that phone isn't known yet; `MediaTest.impatientTapsOnSwitchAreNoFailure` covers the quick taps on an emulator with two cameras.
- Filters: `FaceTrack` places things between two readings of the head instead of guessing ahead from the last two, which doubled the noise of a dim room. The picture on show is 60 to 135 ms old for that (`Lag`), it was 33 before.
- The head's size comes from how far 42 firm points spread, with their depth (`FaceMath.spread`). The width from temple to temple jumped by up to 11% in motion and shrank when the head turned.
- `FaceReader` looks where the head will be, and forgives two missed readings. When a face is really gone, things fade.
- Outlines (`WhityStage`, shader `outline`) flow between the one before and the one after the picture, and ask three pictures about each pixel, so the camera's grain doesn't move the edge.
- Measured on films of a drawn face, dim and noisy, with fast and slow phones: trembling at rest 1.4 to 0.3 pixels on a face of 200, the worst slip in a quick turn 58 to 16. `FaceTrackTest` holds this.
- Website on phones: Cycle is in the bottom bar, Calendar under More.

## v0.49.0: Ask Whity

- `ask-whity` (edge function; rules in `_shared/ask.ts`) passes a question to OpenAI (`gpt-6-luna`, `store: false`) with the secret `OPENAI_API_KEY`. The app has `AskPage.kt`, the website `ask.mjs`; both show the same moods as her stickers.
- Warning signs are found by fixed rules before the AI (English, Hindi, Hinglish), and their card comes even without a key, credit or connection to OpenAI. A crisis or violence is answered by the card alone.
- `CycleAsk.facts` and `facts` in `cycle-engine.mjs` make the lines she may read; `cycle_cases.json` holds both to the same words.
- Limits: 8 a minute and 40 a day for a person, 600 a day for everyone. No question or answer is logged or kept.
- With the dispatch token the function answers the server itself and says why OpenAI refused (`code`): `select net.http_post(...)`, then `net._http_response`.

## v0.48.0: the whole cycle, in four parts

- My cycle has four parts, on the website too: Today, Calendar, Insights and Learn (`CycleTab`, `cycle-pages.mjs`). Pages on top: what may come, self-checks, courses, stories, a calm minute, the pill.
- `CycleEngine` works it out on the device; `web/cycle-engine.mjs` does the same. `scripts/cycle_cases.json` holds 60 made-up women and 320 packs that both must agree on (`node scripts/cycle_cases.mjs` writes it, read the difference first).
- All there is to read is in one file, `feature/cycle/src/main/assets/cycle/content.json`; `node scripts/web_pet.mjs` copies it to the website. Words for the diary come from `scripts/cycle_words.py`.
- `cycle_settings.extras` keeps the pill, self-check answers, read and kept stories and courses (`cycle_keep`, only known fields). A partner gets none of it.
- One forgotten pill, then the next on time, needs nothing; two or more in a row need protection until seven were taken (`CycleMethods.trouble`).
- App only: reminders for the pill at her time (again after 30 minutes) and for water, quiet reminders, the lock behind the phone's fingerprint, face or PIN (`CycleLock`).
- Medical words were written from public guidance (NHS, WHO, NICE, FSRH, ACOG) and not checked by a doctor. Not tried on real phones yet.

## v0.47.0: Whity in video calls, backups that can't be emptied, and winter

- Filters in video calls (`WhityScene`, `WhityStage`, `FaceReader`, `Matte`): the face or the person is found on the phone with MediaPipe's open models, and the finished picture is sent, so older versions and the website see it too. Not on the website: it can't put on a filter itself.
- `ChatBackup` keeps what it knows in the chat database, so a phone whose database was emptied reads the copies in Drive before it writes. Before, it could replace a full backup with an empty one. Unreadable copies are left alone.
- `ColourTuner`: its shader had a name twice and was refused, so the warm colours of v0.46.1 never showed.
- Period days: `WhityCare`, `web/care.mjs`. Whity gives from her own jar.
- `CycleEngine` (chances for each day, forecasts, trends) came with this version; its pages follow in v0.48.0.
- Nothing of this has been tried on real phones yet.
- It snows from 1 December to the last day of February, in the app (`isSnowSeason`) and on the website (`snowSeason`).
- Easter egg, on purpose not mentioned in the app, on the website or in release notes: snow swept along an edge rolls into a ball (`Rolling`). Let go, it drops onto the snowy edge below (`Flight`) and stays there: any card, room row or bar. A lone ball can be pushed on, grows and can go to another card. The next balls on the same edge stack up; three make a snowman. He is silent until the second one, his belly, is there (`Snowman.secret`). A tap then opens his page: hats, scarves, a picture to share, or let him melt.
- At most one snowman on each edge and twelve in all, kept on the device only (`SnowmanStore`, `mw-snowmen`). A lone ball melts after twelve hours. In the app an edge is known by its page (`LocalSnowPage`, `LocalSnowTab`) and its number on it, so when cards are added he can end up on the next one.
- App: `Snowman.kt`, `SnowmanArt.kt`, `SnowmanSheet.kt`, `SnowPile.kt`. Website: `snowman-rules.mjs`, `snowman.mjs`, `snow.mjs`; `snowman-data.mjs` is made from the app's shapes and words by `scripts/web_pet.mjs`.
- While snow lies, the website pans up and down only (`touch-action`): a sideways sweep turned the browser back a page.

## v0.46.1: video that recovers, and chats on every device

Never published on its own: it came with v0.47.0.

- Calls held themselves down: the limit for the picture followed WebRTC's measured speed, and WebRTC can't measure much more than it may send, so one dip meant 240p at 8 fps for good. The limit now depends only on the choice and the number of people (`ceiling`); the measured speed picks the picture's size, never a limit (`chooseQuality`, `web/callpolicy.mjs`). Replayed with two real WebRTC peers and an 8 second dip to 150 kbit/s: 8 fps became 15 to 19 during it, and 720p came back after it.
- `SteadyCapturer`: WebRTC picks the camera's widest range (7 to 30 fps), and phones drop to 7 in a dim room. This asks for one that stays at 20 or more.
- `ColourTuner`: a shader between the camera and WebRTC warms the picture (`Look`: Natural, Warm, Golden; Warm is the default). About one draw per frame; if a phone's graphics refuse, frames pass as they are. Not on the website: there it would cost the call too much.
- "Weak signal" needs three bad readings: loss, delay, or a picture held back below 250 kbit/s. A warm phone makes a smaller picture, not a choppy one. Auto is 720p30; Full HD and 60 fps are choices.
- `ChatBackup` takes in another device's copy before it saves its own (`takeIn`, `newFrom`), and follows it with every start (`ChatBackupWorker.follow`). A new phone whose Drive was still empty the first time used to stop looking for good.
- Not tried on real phones yet.

## v0.46.0: time together

- Friend page → **Time together**: total, this month, a calendar of the dates and the times of each. Both must switch it on; either can stop it or clear it. Web shows the same (`together.mjs`) but can't switch it on.
- `TogetherWorker` looks every 15 minutes (only with at least one friend who agreed), Wi-Fi first, GPS if that is worse than 25 m. `TogetherGrid` turns the place into tags, `TogetherKeys` holds the shared key; see docs/E2EE.md.
- `together_ping` (SQL) compares and keeps the times: one poor fix doesn't end a meeting, two do; gaps up to 75 minutes are bridged, and up to 14 hours when neither phone has moved. Only the phone chosen on that screen counts, not a second one at home.
- Not tried on real phones yet. Google Play would want a declaration for location in the background.

## v0.45.2: chats are there at once on a new device

- Web: `restore.mjs` saves and shows the chats before any picture is fetched (it used to fetch up to 120 photos one by one first, and gave up on all of it after three minutes). Each photo, voice note and video shows its small preview from the backup in its own shape; `media.mjs` brings the real ones, six at a time, the open chat's first, photos before videos. Each is kept encrypted on its own. Videos are not fetched by themselves on mobile data. One that is missing comes with a tap.
- App: `ChatBackup.restoreMedia` downloads five at a time in the same order (`MediaQueue`), skips what is damaged, and carries on after the app was closed (`mediaWaiting`). An open chat redraws when a file lands (`ChatMediaFiles.arrived`).
- A phone that restored from Drive keeps nightly backups on, and saves within the hour after something was sent. Of two phones only one writes: the other leaves a copy alone that is younger than 30 hours (`othersTurn`).

- Old apps: `private.remind_old_phones` (cron, 11:00 and 19:00 in India) pushes a plain notification to phones below `private.settings.oldest_app` until they have updated; `meyouww.vercel.app/get` always has the newest APK; the website says so on every visit to someone whose phone is that old.
- `SelfUpdate.newest` follows GitHub's "latest" page instead of its API, which answers only 60 times an hour per address. Releases carry the same file as `meyouww.apk`.

## v0.45.1: lights in the list, and updates at once

- `ListLight` in front of the last message in the list of chats (`observeLastMine`), on the web too. `web_rooms.reached` works out what arrived on a phone from what Signal still holds for it, so messages sent from a phone and older ones have a light as well. It answers with the message's time, never with when the phone was last used.
- `web_rooms.marks.seen`: when a person last read a chat on any device. Only their own devices are told, so what was read on one isn't new on the others, also for people who don't show what they read.
- `SelfUpdate`: looks every 15 minutes on any connection but roaming (GitHub sends its list only when it changed) and installs at once. `mayClose` holds it back for a call, a recording, playback, typing, an open sheet, or a touch in the last minute. If the app was open, `UpdatedReceiver` leaves a note to tap.

## v0.45.0: every device, and a cycle diary

- Several phones per account (`20261225090000_many_devices.sql`): `claim_only_device` no longer retires the others (at most six; one unused for 90 days goes). `my_phones`, `sign_out_phone`. Your own phones get sealed copies of what you send. All ring; `decline` counts only while it still rings for you, so a late no can't end a call answered elsewhere.
- A fresh phone restores the Google Drive backup by itself (`BackupRestorer`).
- Delivery lights: `web_rooms.marks` keeps two times per person and chat (delivered, read). People who turned read receipts off aren't shown as having read.
- Cycle diary (`20261225092000_cycle_diary.sql`, `CycleLog.kt`, `cycle.mjs`): predictions weigh recent cycles, leave out an odd one, say how sure they are, and use ovulation seen in tests or temperature. Phone and web are held to the same 60 worked cases (`scripts/cycle_cases.json`).
- Calls: `Feed.shape` follows the picture as it turns; `showWhole` is the website's rule for not cutting it.
- Wide screens (840 dp and more): `SideBySide`, and `ChatListScreen` beside `ChatScreen`.
- Less work (`20261225093000_less_work.sql`): a profile only checks a time zone that changed (it took 0.3 s each time); `list_activity` looks at each person once; indexes on links between tables.
- Web: requests end after 20 s (uploads 120 s) and say so; a message without an answer is sent once more under the same id; sent messages and hearts show at once; photos go out as WebP where the browser can write it.
- Functions: call pushes go to all devices at the same time, time out and try once more; failures leave one line of JSON in the logs with no personal data.

## v0.44.0: floating reactions and a Christmas greeting (25 Dec)

- Call reactions: before, only the other side saw one, and it moved once a second. Now `CallManager.react` shows yours too, and `Floating.kt` sends 18 copies up, drawn from one picture each in the draw phase. The call screen asks for the display's fastest rate (`fastestScreen`) only while they fly. The web sends and shows them as well (`callview.mjs`, same numbers).
- The small window over other apps shows your own camera in its corner.
- Christmas Day (the phone's own date): `KusurimasGreeting` takes the place of the loading screen for three seconds, and shows once when the app comes back after being left open overnight. A tapped notification or a share still goes straight there. The web has the same in `index.html`, chosen by `early.js`.
- (Until v0.47.0; since then December to February.) Snow over every page from 24 December to 1 January (`Snowfall`; `snowfall()` in `sky.mjs`). It rests with motion on Calm or Off and in battery saver, and is never drawn over a face in a call.
- It gathers on cards, room rows and bars (`SnowPile.kt`, `web/snow.mjs`, same numbers) and a finger or the mouse sweeps it off; it is back after about a minute and a half. In the app a sideways swipe that starts on snow cleans it instead of turning the page. Nothing of it takes a tap. On the web, snow must stay behind the sign-in page: Google's button refuses clicks while anything is drawn over it.

## v0.43.0: meyouww updates itself (24 Dec)

- `SelfUpdate.kt`: a worker every 6 hours on Wi-Fi fetches the newest GitHub release, checks its SHA-256, package name, signing key and version, and installs it with `PackageInstaller`. It waits until the app has been off the screen for five minutes and no call is on. Android's `InstallConstraints` don't fit: they need this app to be its own installer of record, which a copy from the browser isn't.
- The switch is Android's own "Install unknown apps". While it is off, nothing runs and updates go through the browser.
- v0.17 to v0.19 did this for everyone with a public test key and drew a Play Protect warning. The key is private now, but a warning is still possible: `REQUEST_INSTALL_PACKAGES` is in the manifest for everyone.
- Google plans to require verified developers for apps installed outside Play, worldwide from 2027. That concerns every way of updating.
- `smoke_test.sh` has the app install itself over itself on Android 15, once at once and once after it has left the screen, and fetch a real release that it must refuse.

## v0.42.0: more Whity stickers (24 Dec)

- The owner's Whity_Stickers.zip: packs 23 (On the phone, 21) and 24 (Desi memes, 16). Packs may now hold any number.
- Five are `live`: `res/raw/whity_live_*.webp` plays in the chat (`LivePicture`) and at `/stickers/live/` on the web, and holds still when small or with motion off.
- The phone typing indicator is the owner's own moving sticker; it brings its own dots.
- The web takes sticker pictures from the commit pinned in `web/vercel.json`: move the pin whenever pictures are added.
- A sticker this version doesn't know says so. Versions up to v0.41.0 show an empty bubble.

## v0.41.0: a new call screen on both (23 Dec)

- One design for the web (`web/callview.mjs`, `callstring.mjs`) and Android (`CallPaper.kt`, `CallString.kt`): two faces and a paper-cup string over the flat Living Sky. The string's numbers are the same in both and tested in both.
- Phases: ringing, connecting, live, weak, lost. The string's sag and tremble follow them; Android reads the other side's voice level about once a second, the web about eight times.
- Video fills the screen, your own picture sits in a corner, and the buttons step aside after 5.5 s.
- Web: the call is a modal dialog of its own. Before, a call that came in while a sheet was open could not be answered.
- Messages to a friend without the Android app: a queued "read" tick has no web form, came back as "peer not ready" and blocked the chat's queue for good (`ChatRepository.deliverOutbox`). `PlatformSync.send` now says what became of each item; only a missing browser or a passing fault holds the queue. Their answer from a browser marks earlier messages read.
- `peer_presence` says `typing_on` (`web` or `phone`) while someone types; `set_presence` tells a browser by its sign-in, so older apps are told apart too. Whity in the chat's right corner shows it on both clients.
- A call ended the moment its person left the app: supabase-kt's lifecycle callbacks set the session to `Initializing` when no screen is showing (only once the session has been renewed in that process, so it came and went), `currentUserId()` became null and `CallMesh` ended the call without a word. The callbacks are off (`SupabaseProvider`), a call ends only when its person is really signed out (`isStillSignedInAs`), and `SignedInTest` shows both the habit and the fix on the emulator. Phones in picture-in-picture were spared, as their call screen still counted as showing.
- `CallService` is a `phoneCall` service, and `CrashLog` shows Android's own record of why the app last closed.
- Deep night (`SkyMath.deep`, `deepAt`): black from 22:00 to 04:10 with three star fields, the Milky Way and shooting stars; the page's shadows fall on the grass. Not measured on a real phone.
- Status and navigation bar icons follow the sky (`SkySystemBars`).
- Not tested: real phones, a call over the lock screen, group calls with three real people.

## v0.40.0: the 3D sky on Android, Whity on the web (23 Dec)

- `core/designsystem/.../scene/` draws the web's 3D sky with OpenGL ES 3 behind every screen: `SkyScene` (the port of `web/garden.mjs`), `SkyRenderer` (its thread, how far it turns itself down, and a guard that falls back to the flat sky if a driver ends the app twice), `SkyShade` (what throws shadows) and `SkyBackdrop` (the page behind the app).
- The shaders are shared. After changing them in `web/garden.mjs`, run `node scripts/sky_shaders.mjs`. A web test fails while the two differ.
- Emulators and phones without OpenGL ES 3 get the flat sky, with a flat garden. The smoke test forces the 3D one through the debug preview (`--es sky Night`).
- The website has Whity to pet (`web/pet.mjs`, `web/pet-rules.mjs`). Her rules follow `WhityPetState.kt` and `WhityTalk.kt`; her pictures, movements, lines and festivals are copied by `node scripts/web_pet.mjs`. What she remembers stays in that browser, as the phone's stays on the phone.
- Both apps open with one of two loading screens at random, sign in with the same pill, and have a button to switch camera in a video call.
- Updates: `UpdateViewModel` hands a newer version to `WhityUpdates`. Whity says so at once, then every six hours, and on every other tap; her bubble opens the pop-up. Home's card is only for people who hid her or turned her chatting off. A release's notes need a heading that starts with "What's new" to show up in the app.
- The installed web app asks for the whole screen (`display: fullscreen`): Chrome paints the clock's strip itself in `standalone`, so the sky couldn't reach it. On phones the menu floats over the page.

## v0.39.0: the web's look, wallpapers in the backup, and safer browsers (22 Dec)

- Home's month and the cycle tracker use a tear-off pad (`TearOffPad.kt`), as on the web. A pinned note is an all-day event of your own whose emoji (📌 🌸 🌿 💙) carries the colour, so it is the same note in both places. Android reminds you about it like any all-day event: the evening before and that morning. Marking several period days at once still uses the sheet.
- `WhityDeckCurtain` covers a cold start for about a second, unless a notification or a share opened the app. `InkSpill.kt` covers the way into the sketch pad. `RollingText` rolls button labels. All of them are off when the phone's animations are off.
- A sticker held in the picker can be carried onto the chat (`StickerDrag.kt`). Voice messages can be heard before they are sent (`RecordingPill.kt`).
- `PhotoTurns` remembers on this phone which profile photos to show turned. The crop dialog can turn your own before it is uploaded.
- Not ported: the web's 3D moon, garden and light rays, and the cursor trail.

- The Drive backup includes the wallpapers in chats, so the web can show older ones and a new phone gets them back. A phone never deletes a wallpaper from Drive just because it has no copy itself. Drive keeps the newest 200. Ones removed from the chat leave the backup.
- Settings can sign out all browsers, and a new browser is announced.
- Stickers sent from older web versions show the right picture.
- After a failed sign-in refresh the phone loads its saved session again, instead of asking the server without a sign-in until the next refresh.

## Web: installable, with call alerts (22 Dec)

- The website installs on Android, iPhone, iPad and computers, and stays signed in there.
- Call alerts reach the installed app when it's closed, through Web Push. Not tested yet on real phones or with a real push service.
- The migration `20261222202859_web_calls.sql` and `call-gateway` are deployed.

## Web: chats and sign-in (22 Dec)

- Stay signed in is on by default. It was off, and phones and computers end such a sign-in whenever the browser closes. Only the server saying a sign-in is over signs a browser out.
- Reading back stays in place when messages, edits or pictures arrive. Only changed messages are drawn again.
- Chats open in place on a computer and slide on a phone. A chat opened before shows at once.
- The loading screen is a deck of five cards that shuffles itself, each with a Whity sticker (small copies in `web/assets/load_*.webp`). It lifts away once the first page is ready. Its percentage only shows that something is happening, not real progress. Pages that are still loading show their name in rolling letters.
- Fonts, pictures and stickers stay in the browser for a week or more; pages and code are only sent again when they changed. Files load side by side. Before, every visit downloaded about 1 MB.
- A lost file is fetched again once, then the loading screen offers Try again. When the server can't be reached, a signed-in person sees that they are still signed in, not the sign-in page.
- Calendar and Cycle are a tear-off pad (`web/pad.mjs`, `web/pad.css`). Pull a sheet to tear the month off, tap a day to come closer. A note pinned in Calendar is an all-day event of your own; its emoji (📌 🌸 🌿 💙) carries the colour, so Android shows it too. In Cycle, pinning logs a period day.
- Drag a message to the right to answer it (`web/swipe.mjs`), with a mouse or a finger, as in the app. Message actions also have Copy text.
- Tap a profile photo to see all of it. Turn sets a photo that was saved sideways upright: on this browser for a friend's, for everyone for your own.
- Alarms can be set from Home, Alarms and a chat's + menu. `create_alarm` answers `added`, which `check()` used to treat as an error.
- Stickers can be dragged out of the picker and dropped anywhere on a chat (`web/stick.mjs`); on touch, hold one or pull it sideways. On a wide window ink and stickers use the full width. The extra `wide` field on a mark keeps that place on other computers, and phones show the mark inside their own page.
- The bar under the chat list is gone. Restore and Sync chats are in Profile. Drive's window opens only on a browser that has no chats yet, and syncing is silent.
- Opening Create spills ink from the tap and clears from the middle (`web/spill.mjs`). It is skipped with Motion → Off or the device's reduced motion.
- A ribbon of colours follows the mouse and throws off small shapes (`web/trail.mjs`). It stays away from drawing, placing stickers and calls, does nothing on touch, and is skipped with Motion → Calm or Off.
- Text buttons roll their letters up on hover, keyboard focus and tap (`web/roll.mjs`). Motion → Off turns it off.
- Voice notes record in one pill that opens from the microphone: throw away, a turning stop square, bars that follow the voice, the time, and send. Stopping first lets you listen before sending.

## Web: Living Sky and wallpaper pictures (22 Dec)

- The web has the app's Living Sky on every screen. It replaces the four palettes.
- Behind it are a textured moon in its real phase and a garden, with light that the page's own cards, bubbles and stickers block. Weaker computers get a simpler or flat version. Real graphics chips have not been tested.
- Web chats show the wallpaper's picture instead of only its status.

## Fixes from the security check (22 Dec)

The migration `20261222171741_safety_gaps.sql` and the `call-gateway` and `push-dispatch` functions are deployed, and the website is published. Android has them from v0.39.0.

- Blocking or unfriending cancels shared alarms, plans and waiting wallpapers. A blocked person can't add to the inbox or send files.
- "Turn off everything" also stops ringer changes. With receipts off, senders never learn a wallpaper's outcome.
- Browsers can be signed out from the web or Android, at once. A new browser is announced on the person's other devices.
- Uploads must match the app's own file names and have limits: 40 profile photos, 200 wallpapers, 1,500 chat files and 2 GB per folder for each person. Unused pictures are removed after a day.
- Cloudflare relay passes are cancelled when their owner leaves the call, except a group call's host, whose pass lasts until someone else leaves or the call ends.
- The web syncs from Drive after Google or email sign-in without asking. QR sign-in copies from the phone.
- Web stickers use the phone's names (`web/whity.mjs`), so placed and sent stickers show the right picture on both sides. Packs match the app. Android v0.39.0 also reads stickers older web versions sent.

Still open: web chat keys come from the server and messages aren't signed by their sender, so web chat relies on the server being honest. An admin can still add back someone who left a group.

## v0.38.1: calls on a weak signal, and web fixes (22 Dec)

- Calls repair lost connection messages, lower quality before delay builds up, and connect sooner on Android and the web.
- Web calls show their camera on Android. One sign-in serves every tab. The web uses the app's icon.
- Older drawings copied as text are hidden and filled in by a Drive restore. QR linking carries drawings from v0.38.1.

## Web redesign and phone parity (22 Dec)

- New web look from the Meyouww Web UI kit on every screen, with four colour palettes, a sticker page and a calmer motion option.
- Drawings made on the web now appear on Android, and phone drawings sit on the same message on the web. Before this, web drawings used a message key Android ignores.
- Profile photos, online and typing status, friend permissions, wallpaper delivery status and photo wallpapers work on the web.
- Cycle predictions use the same calculation as Android.
- The web can add its messages and photos to the Google Drive backup. See [the web guide](WEB.md) for what is still Android only.

## v0.36.1 · Voice and video calls

- Call friends and partners or invite available members of a group together. All participants need the update.
- Share your screen, react and use picture-in-picture. Settings → Calls controls quality, sound and notifications.
- [Setup, usage costs, testing and limitations](CALLS.md) cover connection details and the optional Cloudflare relay.

## v0.35.0: Original app update and Google sign-in

- Android 9 and later can update the original v0.33.0 installation with a verified signing certificate transition. Make a backup first.
- The sign-in screen explains interruptions and server errors and offers another Google account picker. It still requires a verified adult birthday.
- The in-app updater skips the separate v0.34.0 package and its installation instructions.

## v0.34.0 (superseded separate package)

- A separate production package can be installed alongside the test app. Back up chats before the production sign-in and verify the restored history and attachments.
- Link previews require opt-in. The notification settings on the phone control how much detail is visible on its lock screen.
- A tracker owner can share dates read-only or grant permission to mark days. Remote ringer access requires a fresh grant after the migration.
- Settings include cloud-backup deletion and a private form to request account deletion or export, or report a privacy concern. Operators must enable the portal and process its queue before distributing this version.

## v0.33.0: wallpaper reactions and editable stickers

- React to wallpapers or remove them from chat and history. Senders can remove them for both people.
- Place a sticker, lift your fingers, and touch it again to move, pinch or rotate. Send publishes the draft. Select Pen to resume drawing.
- Chat artwork appears directly on the conversation. Notifications announce incoming artwork. The pencil now records touch samples between screen updates.
- Women can accept multiple girlfriends. A girlfriend invitation requires a female recipient profile. Men have one partner. When another woman accepts, the inviter’s boyfriend receives a notification if she has one.
- Removed the white stripe along the tops of Living Sky controls.

## v0.32.0: group admins and drawing tools

- Home shows the calendar offline and restores previously loaded events, alarms and contacts. Open screens refresh when the connection returns.
- Long scribbles keep their shape and visible ink follows messages past the edge of the screen.
- Group admins can promote another member from **Manage**. When the last admin leaves, the longest-standing remaining member takes over.
- Choose ink from a colour wheel, slide to adjust line thickness, and erase just the section you touch. Send edits to share them in personal and group chats.
- Pinch a sticker with two fingers while placing it to change its size.
- Navigation and shared controls give light haptic feedback when system touch feedback is enabled.

## v0.31.1: chat drawing controls

- The drawing toolbar and deletion options follow the active chat theme. Tool icons, ink swatches and stroke widths show your current choice.
- The pencil sits next to the message action in all three themes. Opening the editor and pressing buttons respects Reduce Motion.

## v0.31.0: shared drawing editor

- Tap the pencil in a personal or group chat. Pick a colour and line width, draw on a message, and tap Send to share the finished drawing. Scroll lets you move between messages while composing.
- Eraser removes draft strokes, Reset clears the draft. To draw over a sent drawing, long-press its chat entry and choose Draw over this.
- Either person, or any participant in a group, can delete a sent drawing locally or for everyone. Long-press its entry, or tap it with the eraser, to choose. All participants need v0.31.0 for the full drawing and recipient-initiated deletion.

## v0.30.0: group mentions and drawing on chats

- In a group, type @ and choose a member. Their phone highlights the mention in the conversation and in its notification preview.
- In any group or personal chat, open + → Draw on chat. Lift your finger to send a stroke. Hold a sticker in the drawing strip and drag it onto the chat.
- Tap a sticker in the usual picker to send it, or hold it and then tap or drag on the chat to place it. Update both phones to see the artwork in position.

## v0.29.0: who has seen it in groups, message info, poll timers, and a tidier Living Sky (9 Dec)

- Groups: under your messages, the little round faces of who has seen it take the place of the traffic light. Before anyone has, a small ring shows it's on its way (filled once it reached everyone). Your latest message says "seen by 2" or "seen by everyone".
- Message info: hold one of your messages and tap Info (or tap the faces) to see who has seen it and when, who it reached and when, and who it hasn't reached yet. It works in one-to-one chats too. Times are kept for messages from now on.
- Polls: "See votes" shows who picked each choice. Whoever made a poll can add a timer, when making it or later (15 minutes to a week, or close it now). After that nobody can vote or change their vote, and the poll says how long is left.
- Period tracker: tap a colour on the ring (or in its key) to see that phase and its dates right under the ring: when it starts and ends, how far off it is, and what it tends to mean. Tap the middle to go back to today. The ring is a little smaller and her cycle's "Be there for her" buttons sit two to a row, so the ring, her next period and those buttons take far less room.
- Chats are less crowded: bubbles from one person sit close together as one block with a clear gap between people, shadows are shorter so bubbles don't smudge into each other, and a short message keeps its time beside it instead of on a line of its own.
- Buttons: shorter, softer shadows so stacked buttons don't run into each other, and white buttons sit on a matching edge instead of a blue line. The pink tab in the bottom bar stays inside the bar.
- Home: your treats and "Tap to pet · hold to visit her" sit on a small card that reads on any sky and no longer runs under Whity.
- Swiping back from a chat slides it away as before; it no longer shrinks over People with both screens showing through each other.

## v0.28.1: a new period setup with reminders, and Living Sky tidied up (8 Dec)

- My cycle starts with new questions: when your last period started and when it ended (or that it's still going), how long one usually lasts, and the gap between them. Under them you see when your next period is expected.
- If you set up My cycle before, it asks these once more, with your answers filled in, so your last period's real dates are used.
- A reminder two days before your next period is due, at 9 in the morning. On the lock screen it only says "A reminder from meyouww". Turn it off with the settings button next to "Space".
- Predictions use your answers until 3 cycles are marked; after that, the average of the cycles and periods you mark.
- A person's circle has the same colour everywhere in Living Sky: People, the chat header, your friends list, their page and My cycle (girlfriend or boyfriend pink, best friend lilac, friend mint).
- Space: with My cycle or her cycle there, the line under "Space" says so on Doodles too.
- My cycle: next period dates read "13 – 17 Dec" within a month; the "learned from your last cycles" note and the first-months note match the design; the stat tiles are soft white wells.
- First-time questions: the chosen number is a plain dark chip, so all the quick picks fit on one line; Whity peeks over the first card.
- Marking days: days still to come look normal (they just can't be marked yet).
- Settings: Living Sky is labelled as the default look.

## v0.28.0: Living Sky for everyone, and a period tracker that matches its design (8 Dec)

- Living Sky is now the look for everyone who hasn't picked one. If you chose Pastel Whity or Crayon, you keep it, and you can switch any time in Profile and settings → Look.
- In Living Sky, every button now looks exactly like the designs: the same height, roundness, lettering and the soft 3D base it presses into.
- My cycle follows its design: a bigger ring with a raised centre, a line about what's coming next ("Your fertile window starts tomorrow"), a card for the phase you're in, and your recent cycles by month.
- The round settings button next to "Space" holds "Change my numbers" and "Delete my cycle data".
- The first-time questions have a page of their own, with the week to tap your start day, round − and + buttons, and "Start tracking" at the bottom.
- Marking days: period days stand out, expected days are dashed, fertile days are lilac, and a day your partner marked shows his initial.
- Her boyfriend's view is simpler: her ring, her next period, ideas to be there for her, and "Mark a day".
- People: each person's circle takes their relationship's colour (girlfriend pink, best friend lilac, friend mint), and the online circles are the design's size.

## v0.27.2: a period tracker in Space (8 Dec)

- Create is now called Space. Your doodles are still there, under Doodles.
- For women, Space has "My cycle". The first time, it asks when your last period started, how many days there usually are from one period to the next (28 if you're not sure) and how long it lasts.
- A ring shows today's day of your cycle and its phase (period, follicular, fertile, luteal), with your next period's dates, how soon it is, and a tip for the phase you're in.
- Mark period days on a month calendar (tap a day, tap again to unmark), or use "Started today" and "Ended today". For the first three months predictions use your answers; after that, meyouww works them out from the days you mark.
- You can share your cycle with your girlfriend/boyfriend partner. It's off until you turn it on. He then sees it in his Space, can mark days for you (they show his name) and gets "Be there for her" ideas: send a doodle, plan a cosy night, a reminder on the day. Sharing stops by itself if you're no longer partners or one of you blocks the other.
- Only dates are kept, and only you (and your partner, while you share) can see them. "Delete my cycle data" removes everything.

## v0.27.1: who's online, what your relationship allows, Desi & festive stickers (8 Dec)

- People shows the friends who are online right now, in green rings at the top (those you chat with most come first). Tap one to open your chat. A chat's header shows a green dot while they have meyouww open.
- Tap a relationship ("Girlfriend", "Best Friend", "Friend") in People or a chat to see what it lets the two of you do for each other: chat, wallpapers, alarms, reminders and the phone's sound.
- The round button on People now makes a group.
- Living Sky chats show the traffic light again (red, yellow, green) next to the time, with its words on your latest message and on wallpapers.
- Whity follows the time of day: she naps at night (under the Living Sky's night sky), and the Alarms greeting fits the hour.
- In a chat, Whity peeks in only while they have the chat open, and sits at her laptop while they type.
- New sticker pack: Desi & festive.

## v0.27.0: Living Sky screens laid out exactly as their designs (19 Nov)

- Every screen in the Living Sky look now follows its design board: Home, People, chats and the "Send something" sheet, the inbox and wallpaper history, alarms and the alarm for a friend (with a time wheel), a new plan, friends and a friend's page, adding a friend, blocked people, what a friend may do on your phone, Create, the doodle studio, the wallpaper preview, Whity's corner, Settings, and the welcome, sign-in, ID and permission screens.
- At dusk, cards are light lavender with dark text under the purple sky, as in the designs.
- Everything works as before. A few things moved: pinning and clearing a chat are in the sheet behind the chat's name, "Can't make it" for a plan is in its row's menu, and an inbox card is cleared by pressing and holding it.
- Pastel Whity and Crayon are unchanged.

## v0.26.1: no more crash when opening a chat (15 Nov)

- Fixed: opening a chat could sometimes close meyouww straight away (it happened on one phone after its sound was switched between ring, vibrate and silent). The cause was Whity changing her animation at the very moment the chat opened; that no longer crashes, in every look.

## v0.26.0: Living Sky, a third look that follows your day (15 Nov)

- New look in Settings > Look: Living Sky. Every screen sits in a small 3D sky that changes through dawn, day, golden hour, dusk and night with the clock. The sun crosses the sky by day and the moon by night, in tonight's real shape. Stars come out after sunset, clouds drift and hearts float up.
- Puffy 3D buttons, cards and chips that squash when pressed, with soft shadows that fall the way the sun is shining. The tab bar is a glass bar whose pink highlight stretches from tab to tab.
- Whity is alive in this look: on her stickers the ears twitch, tails wag, paws wave and eyes look around and blink. Tap a big Whity to pet her (she hops, hearts pop) and hold her to open her corner. Her speech bubble now points at her head.
- New layouts in this look: new and unread things float higher, the main button floats within reach of your thumb, adding a plan or a friend rises as a sheet, the inbox is a stack of cards, and Settings sections open in place.
- The home-screen widget shows the sky at this hour with the sun or the moon.
- Choose to follow the time of day or keep one sky, and set Motion to Full, Calm or Off. Nothing moves with battery saver or the phone's "remove animations" setting.
- Pastel Whity and Crayon are unchanged.

## v0.25.1: no more surprise sign-in screen when offline (13 Nov)

- Fixed: after a while offline (or when Android had paused meyouww's connection), opening the app could show the welcome and sign-in screens although you were still signed in. It now opens your chats and calendar as usual and catches up by itself once the internet is back.

## v0.25.0: Pastel Whity, a look switch, Google-only sign-in (13 Nov)

- A fresh pastel look: strawberry-milk pages with faint dots, white sticker cards, soft rounded fonts and one berry pink for the main thing to tap. Buttons are big pills that press down, the bottom bar floats and always shows its words, and Whity has one pose for each moment: hopping while things load, waiting at the door when a list is empty, facepalming when something goes wrong.
- Prefer the old crayon look? Profile and settings, Look, Crayon. It changes at once and stays on that phone.
- Sign-in is Google only, and there is no age form any more: Google tells meyouww your birthday (you allow it on Google's screen). Without a birthday from Google, meyouww can't let you in and says how to fix it.
- Fixed: the home-screen widget sometimes asked you to sign in when you were signed in (when the phone was offline for a while). It now keeps showing your chats.

## v0.24.0: Whity talks, dresses up and earns treats (12 Nov)

- Whity now says things in a little speech bubble: thanks when you earn her a treat, festival wishes, what's coming up on your calendar (tap her on Home), how your week went, and silly Whity facts. She chats by herself only now and then.
- Now and then she pops up from the bottom of Create, Inbox, Alarms and Friends to say hi, then ducks back down. Tap her bubble to send her off sooner. She never pops up while you're typing.
- Earn her treats by chatting with someone, sending a doodle, or adding a reminder or alarm: one of each a day. Her jar now holds six, and it still fills back up to three every morning.
- Her treats change: cookies, momos, ice cream and bone biscuits take turns, with laddoos at Diwali, gujiyas at Holi and cupcakes at Christmas and New Year.
- Open the app on days in a row to grow your streak (miss one day and she waits for you). Streaks unlock outfits that stay yours: a bow, a party hat, a flower crown, cool shades and a cosy beanie. Pick one in her corner.
- On festivals she dresses up by herself: diyas at Diwali, Holi colours, a Santa hat at Christmas, a party hat for New Year and a kite for Makar Sankranti, Basant Panchami and Independence Day.
- Her bounce, sway and wobble now move her outfit with her, and her animations are about half the size they were.
- Settings has a new switch, "Whity pops in to say hi", to keep her from popping up and chatting.
- Voice messages show a wave instead of a flat line. It fills in as the message plays, the bars at the play point bounce, and you can tap the wave to jump ahead or back. While you record, a live wave follows your voice.

## v0.23.0: Whity is your pet now (11 Nov)

- Whity lives in the app: she sits on the calendar on Home, in the top card on People, and peeks into a chat while your friend has it open.
- She moves her eyes and looks around. Tap her for a happy bounce with hearts, or stroke her with your finger to pet her: her eyes close, she blushes and the phone purrs. Lots of quick taps make her dizzy!
- Hold her to open Whity's corner: her mood, a treat jar with three treats a day (it refills every morning), and how often you've petted her. Give her a treat and watch her munch it.
- She gets heart eyes on People when you have new messages, hops in a chat when you send something, and dozes off at night or when nobody has played with her for a while. She's never sad.
- Settings has a new Whity card to hide her from your screens (or bring her back) and to open her corner.
- With your phone's animations turned off, she changes poses without moving.

## v0.22.3: a cuter cloud for the widget (11 Nov)

- The widget is now a soft, puffy cloud: round puffs on top, little scallops underneath, two tiny thought-bubble puffs, a cream-to-sky colour, a bit of shine and two sparkles.
- Everything inside (the logo, your pinned people and the buttons) still fits within the cloud at any widget size.

## v0.22.2: nicknames in every notification (11 Nov)

- The custom name you give someone now shows in all notifications: their messages (in groups too), wallpapers and doodles, alarms (also on the ringing screen), invites and requests, and phone-sound changes.
- Nicknames you gave before this update work straight away after opening the app once.

## v0.22.1: a tidier widget with your pinned people, and updates download once (11 Nov)

- Whity's cloud now fits your widget exactly: the meyouww logo, the text and the buttons all sit inside the cloud.
- Your pinned chats show as round photos in the widget. Tap one to open that chat; a red dot means something new.
- Chats and Doodle are now two round buttons in the corner.
- Tapping "Update now" starts one download and closes the pop-up. It no longer pops up again for the same version, so the update isn't downloaded two or three times.
- After that, the button on Home says "Open Downloads", which takes you to the file to install. "Download again" is there only if you need it.

## v0.22.0: Whity's cloud, a home-screen widget (11 Nov)

- New home-screen widget: a crayon cloud with Whity peeking over the edge. Long-press your home screen, tap Widgets, find meyouww and drag "Whity's cloud" out.
- It shows how many new messages you have and from whom, plus your next alarm or reminder.
- Whity's face changes: love eyes for new messages, a wave when you're all caught up, a cosy hoodie at night.
- Tap the message line to open that chat. On the taller size, "Chats" and "Doodle" buttons jump straight there.
- Make it small for just Whity and the count, or bigger for the buttons.

## v0.21.0: voice messages, photos in notifications, a tidier People screen (11 Nov)

- Voice messages: with nothing typed, the red button becomes a microphone. Tap it, talk, then tap send (or the bin to throw it away). Up to 5 minutes, end-to-end encrypted like photos.
- Tap a voice message to play or pause it; only one plays at a time.
- Notifications show the sender's profile photo instead of the first letter of their name.
- People: the big search box is gone. The round button at the top searches; "New group" and "Friends & requests" sit just below.
- Friends need v0.21.0 to hear voice messages; older versions skip them.

## v0.20.1: chats open at the newest message, links you can tap with previews (11 Nov)

- Opening a chat now lands straight on the newest message, without first showing the oldest ones and scrolling down.
- Links in messages are underlined and open when you tap them.
- A link you send shows a preview card with the page's title, a short description and its picture. Your phone makes the card and sends it encrypted, so your friend's phone never visits the site unless they tap.

## v0.20.0: chat backup to Google Drive, and updates through your browser (11 Nov)

- Chat backup: Settings, Chat backup saves your chats in a hidden folder of your own Google Drive. Tap "Back up now", or turn on "Back up every night".
- The backup is locked before it leaves the phone. Google can't read it, and meyouww's server never has it.
- Photos, videos and documents are included if you want; only new ones are sent each time.
- New phone or fresh install: sign in, open Settings, Chat backup, and tap "Restore from Google Drive". Pins, stars and nicknames come back too.
- Signing out reminds you to back up first.
- Updates: "Update now" opens the download in your browser, then you tap the file to install. meyouww no longer installs updates by itself, because Google Play Protect blocks apps that do.

## v0.19.0: pins, stars, search, nicknames, sharing into meyouww, a fuller calendar (10 Nov)

- Pin up to 3 chats to the top: press and hold a chat in People, or use the menu inside a chat.
- Star a message (press and hold it) and find all your stars under the chat's name, in "Media, docs & links".
- Search your chats by name on the People screen, and search the words inside a chat from its menu.
- Give a friend a nickname only you can see: tap their name in the chat. Change it as often as you like.
- Change your own name and ID in Settings, once every 15 days. Your ID stays unique.
- Share photos, videos, PDFs and Word files straight from other apps: meyouww now shows up in the share sheet.
- The calendar shows Indian holidays, a bell on days with a reminder and a clock on days with an alarm. Tap a day to see all of them.
- Reminders now come 10 hours, 2 hours and 1 hour before, and when it starts.
- Setting an alarm asks you to confirm what, when and for whom first.

## v0.18.1: notifications with names again, instant sending, sticker replies (10 Nov)

- Notifications: when the phone wakes the app for a message, a failed first try is now repeated straight away instead of leaving a bare "New message".
- A "delivered" or "read" tick can no longer turn into an empty "New message" on your friend's phone.
- Messages leave the moment you tap Send, and the red, yellow and green lights follow faster.
- Nothing is marked as read while the app is closed or in the background.
- You can reply with a sticker.
- The little peeking Whity in a chat now sits on the left.
- Settings, Background delivery has a new "Push diary" that shows what happened to recent notifications, to help find problems.

## v0.18.0: group chats with polls and reminders for everyone (9 Nov)

- Group chats: tap + on People, then "New group 👥", pick friends and give it a name. Up to 32 people.
- Send texts, stickers, photos, videos and documents to the whole group, end to end encrypted for every person's phone.
- Polls: ask a question with up to 8 choices; everyone taps to vote and sees the results live.
- Reminder for all: pick what and when, and it goes into everyone's calendar with a reminder at that time.
- Each person's name shows above their messages, and notifications say who wrote what.
- Tap the group's name to see who's in it, add or remove people (admins), rename it, mute it, or leave.
- The traffic light turns yellow once everyone has your message and green once everyone has seen it.
- No more empty notifications when a friend on an old version gets or reads your message.

## v0.17.0: media tabs, update pop-up, Google-only, one phone at a time (9 Nov)

- Tap a friend's name in a chat, then "Media, docs & links": every photo, video, document, wallpaper, doodle and link from that chat.
- New versions show a Whity pop-up with everything that's new; "Update now" installs it right from the app.
- After updating, a pop-up lists every change since the version you had.
- Sign in with Google only.
- One phone at a time: signing in on a new phone signs the old one out.

## v0.16.0: photos, videos, PDFs, online status and new stickers (9 Nov)

- Chats send photos, videos and PDFs end to end encrypted (AES-256-GCM per file, key inside
  the Signal message; see E2EE.md). Save to phone for each. Needs migration
  `20261109150000_chat_media.sql` and the push-dispatch bundle (sweeps unfetched files).
- Online / last seen / typing for friends, a typing Whity in the chat and a tiny peeking
  Whity while they have your chat open. Needs migration `20261109160000_presence.sql`.
- 160 new Whity stickers in 16 packs, with a tabbed sticker picker.
- Swipe-to-reply no longer leaves a bubble stuck halfway or bouncing.
- Notifications: a bare "New message" left by a receipt-only push is removed (now and again
  a few seconds later); opening the app clears meyouww's notifications; while a chat is open
  and your messages aren't seen yet, receipts are fetched every 3 s so the lights keep up.

## v0.15.1: lock-screen notifications and phone sound (9 Nov)

- Chat, wallpaper and inbox notifications show in full on the lock screen.
- Ring / vibrate turn Do Not Disturb off first when the app has DND access, and the
  phone gets a moment to apply the switch before it counts as refused.
- Silent receipts need the *receiving* phone on v0.15+: a v0.13 partner still sends
  them the old way. Server side deployed 9 Nov (migration + push-dispatch `a92414f`).

## v0.15.0: smoother chat and navigation (9 Nov)

- Chat keeps the newest message in view when the keyboard or the + tray opens; the
  tray fits its contents; swipe a bubble right to reply.
- Home, People and Create are swipeable pages; every screen change is a full-width
  slide (no more two screens showing at once during the back gesture).
- People: search, Add friend and Requests live in a pop-up behind a + button.
- Chat notifications show the sender and the 4 newest messages. Receipts, reactions,
  edits and saves are sent "silent": no New message for them. Server side needs
  migration `20261109120000_silent_chat_push.sql` and the new `push-dispatch` bundle;
  until deployed, the app falls back to the old call.
- Save to phone for chat pictures; frame a new profile photo in a circle (pinch, drag).
- More clouds and hearts in the sky.

## v0.14.0: crayon UI refresh (9 Nov)

- Builds on v0.13.0: persistent local chats, optional disappearing chats and
  confirmed local chat clearing all retain their existing behavior.
- Refreshed shared cards, buttons, spacing, headings and navigation motion;
  improved onboarding, Home/calendar, People/chat, settings and wallpaper studio
  layouts, including narrow-screen and large-text handling.
- Wallpaper preview opened from a chat stays with that chat's recipient.
  Standalone Create keeps its destination picker.
- Backend, storage, encryption, notification and delivery logic are unchanged
  from v0.13.0. Validation/release progress is in `CODEX_CHECKPOINT.md`.
- CI uses fresh transformed classes to avoid missing Hilt bindings. Native
  previews cover normal and 200% text; large-text button labels grow to fit.

## v0.13.0: chats stay on the phone (9 Nov)

- **Chats are kept on the phone by default.** Messages no longer vanish after being seen. They stay in the phone's encrypted chat database until the person deletes them. The server is unchanged: it only ever holds encrypted envelopes and deletes each one as soon as it reaches the phone (undelivered ones expire after 7 days).
- **Settings → Chats → Disappearing chats** (off by default) brings back the v0.9 Snapchat style for this phone only. *Save in chat* and the "Saved" label only show when it's on.
- **⋯ → Clear chat on this phone** (with a confirmation) deletes one chat's messages from this phone only.
- Chats are still lost if the app is uninstalled or the phone is reset: the chat database and its keys never leave the phone (no cloud backup, by design).

## v0.12.2: phone sound works; light only (8 Nov)

- **Ring / vibrate / mute never reached the other phone.** FCM answered every phone-sound push with 400 INVALID_ARGUMENT (seen in `private.push_log`): the payload carried the sender's ID under `from`, a key FCM reserves. It is now `sender` (`20261108150000_ringer_sender_key.sql`, `visible.ts`, the app), and `push-dispatch` refuses reserved keys.
- **Light only**: the phone's dark mode no longer turns the app dark.

## v0.12.1: chat opens again (8 Nov)

- v0.12.0 crashed when a chat was opened: a stale Gradle build-cache entry left `feature:chat`'s ViewModels (chat list, chat, safety number) out of Hilt's graph, which only fails at runtime. Releases are now built without the build cache, KSP always runs fresh, and `scripts/check_apk_hilt.py` fails CI and the release if any declared class, Hilt ViewModel or worker is missing from the APK.

## v0.12.0: a colourful crayon chat (8 Nov)

- **Chat redesign.** Crayon speech bubbles with tails and comic shadows, coloured by the relationship (lilac friend, yellow best friend, pink girlfriend / boyfriend), faint clouds / stars / hearts behind the messages, day headings on tape, grouped runs, reactions tucked under the bubble, a squish on press, messages sliding in. Wallpapers show as taped-in polaroids; ones from before v0.11 show the phone's Undo copy if it still has it.
- **Tap the name** for a sheet: full photo, Make Best Friend / Girlfriend / Boyfriend (answer or take back an invite), Ring / Vibrate / Mute for a partner, mute, safety, profile.
- **Smoothness.** GitHub builds use a non-debuggable `fast` build type (release speed, shared test key); the app asks for the display's fastest mode (90 / 120 Hz); decoded profile pictures are cached; screens slide and the predictive back gesture plays the pop animation.
- A debug-only `DesignPreviewActivity` lets the emulator smoke test screenshot the chat (`20_chat_*` on `ci-screens`).

## v0.11: instant wallpapers, three levels (8 Nov)

- Wallpapers, chat messages, invitations and alarms are processed inside the push itself (WorkManager is only the fallback), so a wallpaper goes on within seconds even with the phone locked. Every wallpaper is kept on the phone and shown in the chat; ticks became a red / yellow / green traffic light.
- Three levels: friend (everything asks first), best friend (alarms and reminders set themselves; wallpapers ask), girlfriend / boyfriend (all automatic, plus switching the phone to ring / vibrate / mute). One partner at a time, and they must accept. See `DECISIONS.md`.

## v0.10.0: the Kuchhu-chan look, automatic wallpapers, one-go permissions (8 Nov)

- **New look, from the owner's Kuchhu-chan birthday site** (`69nightmare/Kuuchuuu`): a sky-blue world with soft clouds (a starry indigo night in dark mode), cream paper cards with thick crayon outlines, fat pill buttons with a hard ink shadow they press into, titles on pink washi tape, party bunting on Home and Welcome. Fonts: Mochiy Pop One (headings, buttons), Zen Maru Gothic (body), Gochi Hand (handwriting). Contrast rules still tested.
- **The sender picks the screen** (home, lock or both) and the wallpaper goes on by itself for every friend; the receiver is always told, with Undo and Pause, and can still choose Ask first, Pause or Never per friend. Existing friendships were switched to automatic.
- **First launch asks for everything in one go**: notifications, the battery dialog, exact alarms (granted at install on Android 13+ via `USE_EXACT_ALARM`) and full-screen alarms, back to back from one "Allow all" button.
- **Google sign-in reads birthday and gender** (Google's consent screen, People API): adults skip the age question, under-18s are stopped, gender goes to the profile (private, editable in Settings). Email sign-in asks the age question after sign-in. The People API is enabled on `meyouww-a4bb1`; these are sensitive scopes, so until Google verifies the app people see an "unverified app" notice and at most 100 accounts can grant them.

## v0.9.0: nothing kept on the server, simpler studio (8 Nov)

- **Snapchat-style chat.** Messages disappear from both phones once they've been seen and the chat is left; long-press → *Save in chat* keeps one for both people (the save travels inside the encryption). The server only ever held encrypted envelopes, deleted on delivery; undelivered ones now expire after 7 days instead of 30. Saved messages live only in each phone's encrypted database.
- **Wallpapers and doodles leave the server.** The recipient's phone deletes the picture right after downloading it, and a Not now deletes it too; anything left (expired, cancelled, failed) is swept by `push-dispatch` through the Storage API (`20261108110000_ephemeral_media.sql`).
- **Home screen, lock screen or both.** When a friend's wallpaper needs your OK, the notification has *Home screen / Lock screen / Both* buttons, and the inbox asks where to put it, with "let them change it without asking next time". The studio's *Use it* page has *Set as my wallpaper* with the same choice.
- **Quicker sending.** Pictures go as WebP instead of PNG (a fraction of the size).
- **Simpler doodle studio.** One row of tools (Draw, Eraser, Shapes, Text, Stickers, Photo, Move), brush style and size only when drawing, extras (background, save, share, clear) in the ⋯ menu, and one *Next* button.
- **Fits the phone.** Screens use tighter spacing on small phones and a centred column on tablets and unfolded foldables; the preview phone and chat bubbles size themselves to the screen.
- **APK size:** 648 MB → 58 MB (debug, all four ABIs); the release APK carries only the two phone ABIs.

## Backend audit (8 Nov, live server)

Supabase security advisor: 0 errors. RLS on every table; the only direct table reads are each person's own rows; every SECURITY DEFINER function pins `search_path`; nothing in `private` is callable from the app; no public function is callable without signing in; storage buckets are private. Fixed: Supabase's `rls_auto_enable()` helper was executable by anon, pg_net sat in the public schema, event responses could be flipped to spam notifications, some foreign keys lacked indexes (`20261108100000_audit_fixes.sql`). Accepted by design: "signed-in users can execute SECURITY DEFINER functions" (the API is RPCs that check `auth.uid()`).

## Fixed after real-phone testing (7 Nov)

- **No notifications at all.** Supabase projects created since late 2025 don't grant table privileges to the API roles, so the push sender's device lookup failed quietly and reported "0 devices". Fixed by `20261107200000_service_role_grants.sql`; a test push then reached both phones.
- Pushes now also carry a generic, system-shown notification so phones that stop swiped-away apps (Xiaomi, Oppo, Vivo, Realme...) still show something; a catch-up worker and a Server check in Settings → Background delivery cover the rest.

## Phase 1: verified

Checked by CI on every push (`.github/workflows/ci.yml`):

- **Kotlin unit tests (47):** user-ID rules, age gate, onboarding routing, delivery-health checklist logic, palette contrast (WCAG ratios for every text/fill pair), crayon outline geometry (seeded, in-bounds), push handling order (notification before any work, no network in the handler), clock-offset latency, app phase routing.
- **Android lint** with errors failing the build.
- **Debug APK** builds (artifact `meyouww-debug-apk`).
- **Edge Functions:** Deno unit tests (priority policy, TTL, input sanitising) and full type check.
- **Database (pgTAP, 37 assertions):** RLS on every public table; SECURITY DEFINER functions pin `search_path`; a profile row is created for every new user; age gate rejects under-18, unconfirmed and impossible years; ID rules (format, reserved, blocked terms, uniqueness, 30-day change limit, 30-day hold of released IDs); no direct profile updates; push tokens never readable by clients; device registration callable only by service role; a token belongs to one device; a phone that switches account keeps only the newest registration.
- **Emulator smoke test (API 35):** installs the APK, walks welcome → age gate → sign-in, checks the underage path, dark theme and 200% font scale, and fails on any crash. Screenshots are published to the `ci-screens` branch.

## Phase 1: not verified yet

These need your backend (docs/SETUP.md) and real phones:

- Real email-code sign-in end to end (needs custom SMTP and the code in the email template).
- FCM token registration and the closed-app **delivery self-test** on real phones, including a Xiaomi/OPPO/vivo/realme phone.
- The closed-app device matrix (brief §24.4). Not run; no results are claimed.
- Edge Functions running on the hosted project (they are type-checked, not yet deployed).
- A full TalkBack walkthrough on a device.

## Added after Phase 1
- **Continue with Google** on the sign-in screen (Credential Manager + Supabase ID-token sign-in with nonce). Google's name pre-fills the display name.
- Builds now talk to the hosted backend (`config/backend.properties`), share one debug key, and a "Deploy backend" workflow applies migrations, auth settings and functions once `SUPABASE_ACCESS_TOKEN` is added.

## Known limits of Phase 1

- Home shows the greeting, your ID and background-delivery health. The Friends, Create, Chat and Moments tabs arrive with their phases, so there are no empty tabs.
- No profile picture, invite link or QR code yet (Phase 2). No app lock or "log out of other devices" yet.
- Google sign-in works with the shared debug key only until the Play app-signing SHA-1 is registered (see SETUP).
- Account deletion and data export are not in the app yet; the privacy draft says so. They must ship before any public release.
- The library list on the Licences screen is maintained by hand; an automatic generator comes in Phase 8.
- Instrumented (on-device) tests beyond the smoke test are not in CI yet.
- `targetSdk` is 36; behaviour when targeting 37 (Android 17) still has to be tested.
- End-to-end encryption does not exist yet, and nothing in the app claims it.
- The launcher icon is upscaled from a ~450 px sticker; a ≥1024 px square Whity image would make it sharp.
- The privacy policy and terms are drafts without a grievance contact.
