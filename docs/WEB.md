# Meyouww Web

[Open Meyouww Web](https://meyouww-web.vercel.app) with Android v0.37.0 or newer.

[Deploy the web folder to Vercel](https://vercel.com/new/clone?repository-url=https%3A%2F%2Fgithub.com%2F69nightmare%2Fmeyouww%2Ftree%2Fphase-web-link%2Fweb&project-name=meyouww-web&repository-name=meyouww-web)

The Android build and the web client must both include this change. Open the HTTPS site on a trusted computer. In Android go to **Settings → Linked devices → Link a device**. Scan the web QR and compare all six digits before approving. Disconnect from either screen. The debug APK uses a different signing key. It cannot update a production installation. Do not replace or uninstall a working production install to try this out.

## Hosting

The static site is entirely in `web/`. In Vercel use that folder as the project root, select Other and leave the build command empty. Use the current branch until the change lands on the default branch. The deploy link creates a separate copy of just that directory. No server functions, extra packages, environment variables or new database tables are needed. The only backend configuration is the existing publishable URL and key from `config/backend.properties`. If switching projects also change the CSP connect-src entry in `web/vercel.json` and the Android client config.

## Data and session boundaries

- The browser opens a random Supabase Realtime Broadcast topic with the publishable key. Public channels must be enabled. Only encrypted payloads, temporary public keys and transport metadata go through the relay. Vercel serves static assets.
- The QR contains a P-256 ephemeral public key, a random room ID and a two-minute expiry. The phone sends an encrypted challenge. Both peers use ECDH with HKDF-SHA256 and AES-GCM with direction and sequence in authenticated data. The comparison and explicit approval happen before chat data flows. This companion link is separate from the existing Signal messaging sessions. Use a trusted site and never approve a code someone sends you.
- No account token, file content, file path, attachment key, previous Signal key, or device backup is exported. Conversation summaries contain names, dates, counts and flags. Opening one conversation starts a Room observation restricted to that conversation. Its newest 100 visible messages plus all saved or starred messages are selected in SQL. A pinned conversation only changes its placement in the list.
- Unpinning an older message drops it if neither saved nor starred. Starring is local to the owner's phone. An incoming saved message remains pinned even if its local star is removed. The web view does not mark receipts or trigger deletion of disappearing messages. Messages already removed from the phone cannot be restored.
- Text replies go through the Android outbox. The web client can show selected Whity stickers. Other media, drawings and rich interactions stay in the Android app. The phone must stay online with the app running. There is one active link per process. A refresh, disconnect, account change or one-hour limit ends the session. Loss of the other endpoint is detected by heartbeats. No persistent browser message store is used.

## Checks

From the repository root run `node --test scripts/test_web.mjs` with Node 22 or newer, `python scripts/test_web_window.py`, and the Android unit tests including `WebPairingTest`. Serve just `web/` on localhost for development. Before a production release, check with an actual phone and a staging account, including approval, cancel, remote logout, long histories, unread chats, nickname changes, group messages, pin expiry and account switching.

The QR library is Kazuhiko Arase's qrcode-generator, upstream blob df13f829bf41f36b82f0ed85751ed3b4c39cfeb8. Its MIT licence is in `web/vendor/LICENSE.txt`. Font licences are in `web/assets`. Whity artwork remains the app owner's, as described in ASSETS.md.
