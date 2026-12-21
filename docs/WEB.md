# Meyouww on web and Android

Open [Meyouww](https://meyouww.vercel.app/) on a trusted computer. Sign in or create your account using email or Google. Use the same account on Android. Open the updated Android app once to register for shared messages.

## Sign in with a phone

1. Select **Sign in by QR code** on the website. Turn on **Stay signed in** only on a computer you control.
2. In Android v0.38.0 or later, open **Settings → Linked devices → Link a device**. Scan the QR code on the official website.
3. Check that all six digits match. Approving signs the browser into the full account, including private plans and period tracking.
4. Keep the app open while recent chats copy. Once the site opens you can close the app. You still need internet on the computer.

The website shows the latest 100 visible messages plus older saved or starred messages per chat. QR import includes text and supported stickers. Older media may appear as labels. You can repeat the transfer from **Account → Copy from phone by QR**. Current friends and groups appear in one chat list. New shared messages are addressed to registered devices. A friend who has never used the website can receive them after opening the updated app.

Sign out from **Account**. Use **Clear copied history** to remove the local import. The phone’s chat history is unaffected. Review [browser storage and privacy](https://meyouww.vercel.app/privacy.html) before using a shared computer.

Android v0.37.0 supports only the [temporary mirror](https://meyouww.vercel.app/mirror.html), which needs the phone online and closes after an hour.

See [hosting and testing](WEB_BROWSER.md) for setup details.

## Checks

From the repository root run `node --test scripts/test_web.mjs` with Node 22 or newer, `python scripts/test_web_window.py`, and the Android unit tests including `WebPairingTest`. Serve just `web/` on localhost for development. For live interoperability, check with an actual phone and a staging account, including approval, cancel, remote logout, long histories, unread chats, nickname changes, group messages, pin expiry and account switching.

The QR library is Kazuhiko Arase's qrcode-generator, upstream blob df13f829bf41f36b82f0ed85751ed3b4c39cfeb8. Its MIT licence is in `web/vendor/LICENSE.txt`. Font licences are in `web/assets`. Whity artwork remains the app owner's, as described in ASSETS.md.
