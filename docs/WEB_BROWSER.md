# Meyouww Web

The `web/` directory is a static Vercel project. Keep the included headers and sticker rewrite. The Google web client must list `https://meyouww.vercel.app` in its authorized JavaScript origins. Supabase must accept that client ID for Google sign-in. Email uses the existing code template.

Open `/` for Google or email onboarding. Open `/phone.html` for independent QR sign-in with Android v0.38.0 or later. The phone approves a short-lived, single-use challenge over the encrypted link. The web-login function verifies the proof, session and approved account, then exchanges a server-generated token for a separate browser session. Only the production origin is enabled. Keep the service key on the server. The browser saves copied texts, sticker IDs and media descriptions in a per-account IndexedDB vault. Separate encrypted previews populate the list without fetching every thread. The legacy temporary mirror lives at `/mirror.html`. See [Web privacy](../web/privacy.html).

The server restricts rooms to the owner for notes, current friends or current group members. Clients wrap an AES-GCM content key for each registered device with Web Crypto RSA-OAEP. This design relies on the service to supply public keys. It does not provide Signal forward secrecy. Native Android deliveries still use Signal. The sender also tries to deliver an encrypted copy to existing browsers. Android reads shared web sends into the same local chat and skips mirrored phone deliveries. Older phone messages require a QR import. Large files can appear as thumbnails or filenames. Metadata, votes, reactions and pins are visible to the service. Period logs and account features reuse the app’s RPCs.

Calls are direct WebRTC connections with STUN. NATs requiring a relay may prevent connection. Calls, incoming messages and reminders are checked while the web app is running. Browsers cannot provide Android lock-screen alarms in this implementation.

Run `node --test scripts/test_web.mjs` and `python3 scripts/test_web_window.py`. The Web app checks workflow also tests a public relay handshake using synthetic data and tests a local copy of the site with fixture accounts. Real OAuth consent, phone interoperability, microphone and camera behavior require separate live checks.

The original Meyouww artwork, Fredoka, Nunito and Gaegu are reused. Font license files are in `web/assets`.
