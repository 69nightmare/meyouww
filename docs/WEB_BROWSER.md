# Meyouww Web

The `web/` directory is a static Vercel project. Keep the included headers and sticker rewrite. The Google web client must list `https://meyouww-web.vercel.app` in its authorized JavaScript origins. Supabase must accept that client ID for Google sign-in. Email uses the existing code template.

Open `/` for Google or email onboarding and independent browser chats. Open `/phone.html` to pair with an Android phone. The linked view is ephemeral. Browser messages are independent from Android Signal history. A recipient must enroll a browser before they can receive web messages. There is no recovery for a cleared private key. See [Web privacy](../web/privacy.html) for the storage model.

The server restricts rooms to the owner for notes, current friends or current group members. Clients wrap an AES-GCM content key for each designated browser with Web Crypto RSA-OAEP. This design relies on the service to supply public keys. It does not provide Signal forward secrecy. Metadata, votes, reactions and pins are visible to the service. Period logs and account features reuse the app’s RPCs.

Calls are direct WebRTC connections with STUN. NATs requiring a relay may prevent connection. Calls, incoming messages and reminders are checked while the web app is running. Browsers cannot provide Android lock-screen alarms in this implementation.

Run `node --test scripts/test_web.mjs` and `python3 scripts/test_web_window.py`. The Web app checks workflow also tests a public relay handshake using synthetic data and tests a local copy of the site with fixture accounts. Real OAuth consent, phone interoperability, microphone and camera behavior require separate live checks.

The original Meyouww artwork, Fredoka, Nunito and Gaegu are reused. Font license files are in `web/assets`.
