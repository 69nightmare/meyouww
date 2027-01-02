# Meyouww on web and Android

Open [Meyouww](https://meyouww.vercel.app/) on a trusted computer. Sign in or create your account using email or Google. Use the same account on Android. Open the updated Android app once to register for shared messages.

## Restore chats after Google sign-in

The first time you sign in on a browser with Google or email, Meyouww syncs from your Drive backup by itself, without messages about it. Chats stay on that browser, so signing in there again doesn’t open Google Drive’s window. QR sign-in copies recent chats from your phone instead. Browsers only let Google open its window from a click, so if it can’t open straight away it opens on your next click. Google asks for access the first time. You can also use **Profile → Restore from Google Drive** at any time. Profile shows when chats were last copied, or why they couldn’t be. Choose the same Google account that holds your Android backup and approve access to Meyouww’s private app folder. The browser opens the newest available backup locally and saves the latest 100 visible messages per current chat plus older pinned and starred messages. Newer web messages still appear. You can close the phone and reopen these chats without granting Drive access again on this browser.

The backup only covers the time through its last successful save. To refresh it, back up again in Android settings and restore again on the web. For a missing backup or a history file over 64 MiB, use **Chats → Sync chats** with your phone. Your latest photos and voice notes come back too. Videos and documents stay on Android. **Profile → Clear copied history** clears local imports only.

## Lost computer or a browser you don’t know

Your other devices show a message when a new browser signs in. To sign one out, open **Profile → Your browsers** on the web. To sign out all of them, open **Settings → Linked devices → Sign out all browsers** on Android (after v0.38.1). It loses access at once.

## Back up from the web

Choose **Profile → Back up now** and pick the Google account you use for Android backups. The browser adds web messages, photos, voice notes and drawings to the same encrypted backup. Your phone’s messages in it are kept. My notes aren’t included. The web needs a tap each time. Nightly backups run on Android.

## The same account in two places

| Feature | Phone and web |
|---|---|
| Drawings and stickers on chat | Hang from the same message, at phone size, in both, with the same Whity. To remove one, open the message’s menu or **+ → Drawings here**. Everyone needs Android v0.38.0 or later. |
| Living Sky | The same colours, hours, buttons and cards. Choose a sky or its motion in **Profile → Look**. |
| Wallpapers | Send a sketch or photo from **Create**. The Android app applies it on your friend’s phone, following their permissions. The chat shows the picture if this browser sent it, the server still has it or your Drive backup includes it. Backups include wallpapers from Android v0.39.0. |
| Time together | Android phones count it between friends who have each said yes once. See it, leave someone out, stop or clear it in either place; saying yes needs the phone. |
| Time on calls | In all and by month, the same in both, on the page with the calls. |
| Profile photo, name, friends and permissions | One account. Change them in either place. |
| Cycle, calendar and alarms | One database and the same cycle calculation. The cycle has the same four parts as in the app (Today, Calendar, Insights, Learn), with stories, self-checks, courses, the pill and pregnancy. Reminders and the fingerprint lock are in the app only. |
| Ask Whity | The same page, answers and stickers. Each browser and phone asks for a yes of its own. |
| Pinned messages | Shared: pinned for everyone in the chat, at most three, in the app from 0.50 on. A pinned chat is yours alone, on each browser and phone. |
| Online and typing | Shared both ways. |

Videos sent from a phone show a preview, and play once your Drive backup has brought them here. Still Android only: sending videos, documents, poll timers, reminders for everyone, nicknames, applying wallpapers, full-screen alarms and the home-screen widget.

## Sign in with a phone

1. Select **Sign in by QR code** on the website. Turn off **Stay signed in** on a shared computer.
2. In Android v0.38.0 or later, open **Settings → Linked devices → Link a device**. Scan the QR code on the official website.
3. Check that all six digits match. Approving signs the browser into the full account, including private plans and period tracking.
4. Keep the app open while recent chats copy. Once the site opens you can close the app. You still need internet on the computer.

The website shows the latest 100 visible messages plus older saved or starred messages per chat. QR import includes text and supported stickers. Older media may appear as labels. You can repeat the transfer from **Profile → Sync chats**. Current friends and groups appear in one chat list. New shared messages are addressed to registered devices. A friend who has never used the website can receive them after opening the updated app.

Sign out from **Profile**. Use **Clear copied history** to remove the local import. The phone’s chat history is unaffected. Review [browser storage and privacy](https://meyouww.vercel.app/privacy.html) before using a shared computer.

Android v0.37.0 supports only the [temporary mirror](https://meyouww.vercel.app/mirror.html), which needs the phone online and closes after an hour.

See [hosting and testing](WEB_BROWSER.md) for setup details.

## Install it as an app

- **Android:** open the website in Chrome and tap **Install Meyouww**, or use the browser's menu → **Install app**.
- **iPhone and iPad:** in Safari, tap **Share → Add to Home Screen**. Open it from the home screen and sign in there once.
- **Computer:** select **Install app** at the top of the sign-in page or in **Profile → App and calls**.

The installed app stays signed in. Then tap **Turn on call alerts** so voice and video calls reach it when it's closed. The alert keeps repeating on Android and computers until the call ends. iPhones show it once and need iOS 16.4 or later. Tap it to open the call, then answer. Phone settings such as Do Not Disturb and battery saver still apply. Only the Android app can show a call full screen on a locked phone.

## The sky behind the app

The moon has tonight’s real shape, and the garden and light follow the time of day. Bubbles, cards, stickers and drawings throw shadows through the light. It needs WebGL 2 and a graphics chip. The scene gets simpler by itself if the computer is slow, and other browsers show a flat sky. **Motion → Calm** holds it still and **Off** also removes the small animations. It also rests after two minutes without a touch.

## Checks

From the repository root run `node --test scripts/test_web.mjs` with Node 22 or newer, `python scripts/test_web_window.py`, and the Android unit tests including `WebPairingTest`. Serve just `web/` on localhost for development. For live interoperability, check with an actual phone and a staging account, including approval, cancel, remote logout, long histories, unread chats, nickname changes, group messages, pin expiry and account switching.

The QR library is Kazuhiko Arase's qrcode-generator, upstream blob df13f829bf41f36b82f0ed85751ed3b4c39cfeb8. Its MIT licence is in `web/vendor/LICENSE.txt`. Font licences are in `web/assets`. Whity artwork remains the app owner's, as described in ASSETS.md.
