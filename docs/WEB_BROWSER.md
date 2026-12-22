# Meyouww Web

The `web/` directory is a static Vercel project. Keep the included headers and sticker rewrite. The Google web client must list `https://meyouww.vercel.app` in its authorized JavaScript origins. Supabase must accept that client ID for Google sign-in. Email uses the existing code template.

Open `/` for Google or email onboarding. Open `/phone.html` for independent QR sign-in with Android v0.38.0 or later. The phone approves a short-lived, single-use challenge over the encrypted link. The web-login function verifies the proof, session and approved account, then exchanges a server-generated token for a separate browser session. Only the production origin is enabled. Keep the service key on the server. The browser saves copied texts, sticker IDs and media descriptions in a per-account IndexedDB vault. Separate encrypted previews populate the list without fetching every thread. The legacy temporary mirror lives at `/mirror.html`. See [Web privacy](../web/privacy.html).

The server restricts rooms to the owner for notes, current friends or current group members. Clients wrap an AES-GCM content key for each registered device with Web Crypto RSA-OAEP. This design relies on the service to supply public keys. It does not provide Signal forward secrecy. Native Android deliveries still use Signal. The sender also tries to deliver an encrypted copy to existing browsers. Android reads shared web sends into the same local chat and skips mirrored phone deliveries. Older phone messages require a Drive restore or QR import. Large files can appear as thumbnails or filenames. Metadata, votes, reactions and pins are visible to the service. Period logs and account features reuse the app’s RPCs.

Calls are direct WebRTC connections with STUN. NATs requiring a relay may prevent connection. Calls, incoming messages and reminders are checked while the web app is running. Browsers cannot provide Android lock-screen alarms in this implementation.

Run `node --test scripts/test_web.mjs` and `python3 scripts/test_web_window.py`. The Web app checks workflow also tests a public relay handshake using synthetic data and tests a local copy of the site with fixture accounts. Real OAuth consent, phone interoperability, microphone and camera behavior require separate live checks.

The original Meyouww artwork, Fredoka, Nunito and Gaegu are reused. Font license files are in `web/assets`.

## Drive restore

Keep the browser OAuth client and Android OAuth client in the same Google project with the Drive API enabled. The existing Google login still uses the ID token and nonce. After a Google or email sign-in on a browser without a copy, `syncFromDrive` requests only `drive.appdata`, from the sign-in click or the next one, because browsers block the window otherwise. The Restore dialog requests the same scope with the GIS token client. No Drive credential is stored in the user session. The browser reads the newest `meyouww-chats-v1` file, authenticates the Android AES-GCM manifest with the existing signed-in `backup_key` RPC and validates the owner. It only stores a filtered subset of messages and previews in the local encrypted vault. The 64 MiB manifest cap excludes separate media files.

To verify against a real account, create an Android backup containing text, a sticker and an older starred message. Sign in to a fresh web browser with the same account, grant Drive access, and verify the restored conversation with the phone offline. Check refresh, a repeated restore and clearing the browser copy. The automated tests use synthetic backups and mocked Google authorization.

## Drive backup

`web/backup.mjs` merges shared messages into the manifest that `ChatBackup.kt` writes, using the same rows as `PlatformSync.parse()`. It only adds messages, applies newer edits and marks messages deleted for everyone. An unreadable backup is never replaced. The old file is deleted after the new one is listed, and a phone backup that finishes meanwhile wins. A later phone backup is written from the phone’s own database.

## Drawings

`web/marks.mjs` follows `ChatArt.anchored()` and `position()` in `ChatArtLayer.kt`. Anchors are row keys: `m:<message id>`, `w:<wallpaper id>` or `e2ee`. Wide windows keep a 400 px page on the side of the anchored message. Change both files together. `web/cycle.mjs` mirrors `CycleMath` and shares its test cases.

## Installed app and call alerts

`web/manifest.webmanifest` and `web/sw.js` make the site installable. The worker keeps only the offline page, never the app. `web/install.mjs` holds the install steps and the alert switch. A browser saves its push address through `web_push`; `call-gateway` makes the signing pair on first use, keeps it in `private.settings`, and sends `invite`, `missed` or `taken` through `_shared/webpush.ts`. `scripts/test_web_install.mjs` delivers real push messages to the worker.

## Living Sky

`web/sky.mjs` mirrors `Sky.kt` and `LivingSky.kt`; `scripts/test_web.mjs` compares the colours with the Kotlin file. `web/garden.mjs` is the WebGL 2 scene, without libraries: displaced meshes with triplanar textures, instanced grass and flowers in the wind, image-based light with a filmic curve, soft shadows, GTAO and light shafts. The shafts read a small picture of the page’s boxes, stickers and drawings, listed in `boxes` and `cutouts` in `sky.mjs`. Add new kinds of cards there. Set `localStorage['mw-scene']='force'` to run the scene on a software renderer.

Run `scripts/test_web_ui.mjs` and `scripts/test_web_screens.mjs` against a local server on port 4173. Set `TEST_BROWSER=chromium` to use Playwright’s own browser.
