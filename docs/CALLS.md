# Meyouww calls · v0.38.1 (60)

## Picture and speed since v0.46.1

What a call may send depends on the chosen quality and the number of people in it, never on the measured speed. WebRTC
fits the picture to the line by itself; the app only picks a size that moves smoothly: 240p under 260 kbit/s, 360p under
600, 480p under 1,100, 720p above, 1080p above 3,500 if Full HD is chosen. Frame rate stays at 30 (20 with five or more
others). Under More options → Connection, "held back by the connection" or "by this phone" is WebRTC's own account.
The sections below describe earlier versions.

## Weak signal and delay in v0.38.1

- **Repair:** a lost offer or answer is repeated twice with every candidate found since, then replaced. Earlier builds waited for the lost answer and ended the call after about 30 seconds. Both sides now try for about 55 seconds, inside the server's 65-second seat.
- **Delay:** quality also drops on a slow round trip, 360p above 0.7 s and 240p above 1.2 s. Ceilings sit above the current tier so a recovered link can climb out. Voice uses 24 to 32 kbps on the lowest tier.
- **Setup:** links start with STUN after at most 0.7 s and add the relay when it arrives.
- **Web:** `web/calls.mjs` and `web/callpolicy.mjs` follow the same rules and open the same data channel (ID 42), which Android needs before it shows a camera. Relay access from the website needs the `call-gateway` function deployed with its CORS headers.

`scripts/test_web_calls.mjs` runs a real call between two browsers. With `NET=1` it also drops 18% of packets and cuts the connection for nine seconds. Physical phones on mobile data still need testing.

## Installation

All participants need v0.36.1 or later. Back up important chats and attachments before updating. Leave the original app installed. Download the [signed APK](https://github.com/69nightmare/meyouww/releases/download/v0.38.1/meyouww-v0.38.1.apk) and check its SHA-256 against the checksum on the release page. Android 9 or later should offer **Update** for the original package. Stop if it offers **Install** or reports a signature conflict. Open the original conversations, verify local messages and media, and test Google login on a spare test account before signing out of any primary device. Android 9–12 need particular attention with signing-key rotation.

The package remains `com.meyouww.app`. v0.34.0 was a different package. Nothing merges or deletes that installation. This release uses the existing protected signing identity and v0.35 rotation proof. A future build must use a version code above 60. Preserve the existing keystore and public lineage.

## Incoming calls and weak networks in v0.36.2

Allow notifications and keep the Incoming calls channel audible. On Android 14 and later open **Settings → Calls → Full-screen calls** to grant full-screen access. On an unlocked phone Android normally shows a banner. Locked phones can wake to a full-screen invitation. Calls respect ringer volume and Do Not Disturb. The default sound uses the opening 45 seconds of Ring.wav. Reset an in-app selection with **Use Meyouww ringtone**. System channel overrides still apply.

Update both phones. Each sender can drop to 480p, 360p or 240p, with an 8 fps target and 100 kbps video ceiling under severe congestion. The app keeps the video track active while backing off. Sustained recovery raises the target. A stalled network can still interrupt media. Confirm that the same call recovers without a camera toggle. Test locked-screen ringing, answering with the camera off, decline, remote cancellation and timeout on physical phones. The verification record below covers the earlier v0.36.1 baseline.

## What's included

Open a direct chat with any confirmed friend, best friend or partner, or a group. Use the handset or camera in the header. Group calls ask for confirmation and invite current eligible members together. Busy phones and members blocked by the host are excluded. Declining leaves the rest ringing. Each connected pair negotiates its own WebRTC connection. Calls between nonfriends are possible only inside a group they both belong to. Other members of that group can see who is participating. Group names remain in the existing encrypted chat store.

- Answer with the camera off from notifications. Opening a video invitation also offers a camera choice. Enable microphone, camera and notifications as prompted. To change permissions later use Android Settings → Apps → Meyouww → Permissions or Notifications.
- In a voice call, use More options to request video. The other party must agree and each person switches on their own camera. For groups start a new video call. The camera button returns a video call to audio for that sender.
- In a video call tap to reveal controls. Drag your preview, double tap to swap in a direct call, use Switch for the other camera, and More options for screen sharing, connection diagnostics and reactions. Stop sharing from the call or notification. Prefer one-app capture. The system can exclude protected content.
- Use the down arrow to chat. The ongoing notification and chat banner return to the call. Home opens PiP for eligible video calls when allowed. Open Android Settings → Apps → Special app access → Picture-in-picture → Meyouww if disabled.
- Tap the latest call card under the conversation header for the most recent 100 calls and callback. Settings → Calls covers video limits, processing, speaker, sound, vibration, reactions, PiP and total call time. Statistics use the date of the call start in India. Group duration measures the room, not individual talk time.

### Picture and sound

Settings → Calls → Auto and **Prefer 60 fps in HD** are the defaults. For a two-person call with a compatible camera the app prefers 1080p60, then 720p60. The Full HD setting also allows both. Balanced caps resolution at 720p. Auto reduces quality first for packet loss, weak links, groups or heat. A 60 Hz screen or a camera app's high-speed recording mode does not guarantee a usable 60 fps Camera2 stream. Screen sharing targets 15 fps. The higher rates are targets. Encoding, exposure, lighting and receiver limitations can reduce actual frames.

Under More options → Connection, check **Sending** and **Receiving** separately on each phone. The fps numbers come from outbound and inbound WebRTC statistics. A dash means no sample yet. The outgoing resolution is based on the encoded stream. The quality name is just a target. On good links the 60 fps setting requests 1080p at 6.4 Mbps of estimated outgoing capacity or more, and allows 720p at 3.8 Mbps or more. Lower thresholds for staying at the current rate reduce switching. A phone can send and receive different formats. Group calls with multiple peers reduce the camera load.

Opus uses a 48 kHz RTP clock. The sender allows up to 64 kbps for voice and prioritizes it during congestion. Opus can send repair information in the next packet. A 48 kHz label confirms the negotiated codec clock, not a measured microphone bandwidth. Bluetooth headsets can reduce audio quality. For a clean test compare a wired headset and the built-in mic in a quiet room.

## Service setup and security

The app uses native Kotlin, Compose, Hilt, DataStore and the maintained [WebRTC Android library](https://central.sonatype.com/artifact/io.github.webrtc-sdk/android/150.7871.10). Google ID tokens authenticate to Supabase Auth. Firebase supplies FCM only. No Firebase Auth migration, Firestore or Realtime Database rule change, Firebase Functions, Blaze upgrade, Worker, DNS record or VPS is needed.

1. Open [Firebase project settings](https://console.firebase.google.com/project/meyouww-a4bb1/settings/general). In Your apps choose Android `com.meyouww.app`. Check its SHA certificate fingerprints below. If missing choose Add fingerprint and save one at a time. Do not replace the existing debug client or Web client.
2. In [Google Cloud credentials](https://console.cloud.google.com/apis/credentials?project=meyouww-a4bb1) open the release Android OAuth client. Check the original package and SHA-1. If that combination is missing, use Create credentials → OAuth client ID → Android. The existing Web OAuth client must remain the audience accepted by Supabase's Google provider. Keep the existing profile and birthday consent checks.
3. Firebase project settings → Cloud Messaging → Firebase Cloud Messaging API (V1) must be enabled. Existing signed-in phones register their FCM tokens through register-device. Existing server secret FCM_SERVICE_ACCOUNT stays in Supabase. Do not download a new service account or put it in source. If push fails, use the in-app delivery test before placing a call.

| Production certificate | Fingerprint |
|---|---|
| SHA-1 | B4:75:23:86:73:54:45:D8:89:D2:40:31:AA:31:19:5C:D2:96:57:44 |
| SHA-256 | C0:78:1D:A4:89:49:A8:FB:12:81:48:3B:74:9F:F4:42:B7:44:11:FB:FF:D3:14:D8:DC:A6:9E:A3:38:EE:8A:09 |

For an existing installation check migration history and function names first. Do not repeat a deployed migration. For a fresh project with the app's previous migrations and FCM dispatch working, apply the calls migration with the existing Supabase migration process. In Edge Functions → Deploy a new function → Via Editor use `call-gateway` and the generated single file in supabase/bundled. The function verifies either the private dispatch header with the existing server check or the user JWT and live session through the call RPC. Use the repo's function configuration so the legacy JWT gateway does not reject the database webhook. The app never receives server-side variables.

Supabase supplies SUPABASE_URL, SUPABASE_ANON_KEY and SUPABASE_SECRET_KEYS or SUPABASE_SERVICE_ROLE_KEY. The existing MEYOUWW_SECRET_KEY override, FCM_SERVICE_ACCOUNT and private settings push_dispatch_url and push_dispatch_token remain server-side. Build secrets are the existing MEYOUWW_KEYSTORE_BASE64, MEYOUWW_KEYSTORE_PASSWORD, MEYOUWW_KEY_ALIAS and MEYOUWW_KEY_PASSWORD with MEYOUWW_CERT_SHA256. Never paste credentials into an issue, chat or screenshot.

## Optional relay service

1. [Create a Cloudflare account](https://dash.cloudflare.com/sign-up) and verify the email. Choose the account, then **Realtime → TURN Server**. A domain is unnecessary. Check any billing or subscription prompt before proceeding. If you cannot risk overages, stop and leave TURN disabled.
2. Create a TURN key named Meyouww. Save the key ID and one-time secret in your password manager. This is a TURN key, not a global account API key.
3. In [Supabase Edge Function Secrets](https://supabase.com/dashboard/project/zjjhihhttsqpmucgnneh/functions/secrets), use Add another to enter TURN_KEY_ID and TURN_KEY_API_TOKEN with those two values. Set TURN_ENABLED to the lowercase word true only if approved. Click Save. No APK rebuild is necessary.
4. Place a new call on two networks. In More options look for Direct or Relayed. A direct connection does not verify TURN. For a relay test use a controlled Wi-Fi test network that permits the configured TURN transports but prevents direct peer paths. Verify Relayed on both phones. Check Cloudflare usage after the test.
5. Check Realtime usage and Billing regularly. Set a budget alert where offered. Set TURN_ENABLED to false to stop new grants. Revoke the key in Cloudflare to respond to leakage. Existing grants can outlive the toggle. Never treat a notification as a hard spending limit.

The gateway issues credentials valid for one hour to accepted call members only, with renewal approximately 50 minutes into each cycle. Default ICE includes free STUN at stun.cloudflare.com port 3478. Cloudflare supplies UDP/TCP and TLS endpoints including 443, 3478 and 5349. Direct connections are preferred. Relay allocation can fail with blocked networks, expired credentials or provider limits. No call-duration timer is imposed. Unanswered invitations expire after 45 seconds. Stale connections expire on a server lease, with periodic cleanup. Signaling checks are frequent during setup then slow down in established calls. FCM contains an opaque room ID and event only. Acknowledgement controls the Ringing label.

The backend checks active sessions, relationship or current group membership, blocks, individual room participation and request limits. Raw tables are private with RLS and no client grants. The public RPC delegates to a restricted function. SDP and ICE are transient, cleaned on call closure or after roughly two minutes. Cloud backups and database logs may retain data longer. Metadata includes participants, status, timestamps and call type. No media recordings are made. DTLS-SRTP encrypts media in transit. This relies on trusted signaling and does not independently authenticate the far endpoint. Peers may see IP addresses. TURN can see transport metadata and byte volume. Network data, particularly in groups, can identify participants. Disclose these facts to testers before calling.

## Cost model for a two-person call

30 days, decimal GB. Model per direction including audio and a 10% transport allowance. Actual adaptive bitrate, packet loss, camera motion and screen content differ. Each phone sends and receives. Direct figures are each phone's data, with zero TURN traffic. If both endpoints relay for every minute, the same numbers approximate combined Cloudflare edge-to-client egress across both directions, before extra TURN overhead. A single relayed endpoint can bill less. Never double this estimate to count relay ingress as well.

| Stream | Per sender before allowance | 1 hour/day | 3 hours/day | 6 hours/day |
|---|---:|---:|---:|---:|
| Voice | 0.064 Mbps | 1.9 GB | 5.7 GB | 11.4 GB |
| 360p | 0.544 Mbps | 16.2 GB | 48.5 GB | 96.9 GB |
| 480p | 0.814 Mbps | 24.2 GB | 72.5 GB | 145.1 GB |
| 720p30 | 1.614 Mbps | 47.9 GB | 143.8 GB | 287.6 GB |
| 1080p30 | 3.064 Mbps | 91.0 GB | 273.0 GB | 546.0 GB |
| 720p60 | 3.264 Mbps | 96.9 GB | 290.8 GB | 581.6 GB |
| 1080p60 | 5.564 Mbps | 165.3 GB | 495.8 GB | 991.5 GB |

**High-usage warning.** At six hours per day of fully relayed 1080p60 at this rate, a 31-day month reaches about 1,025 GB. That implies roughly US$1.25 in additional usage, assuming no other consumption. Heavy retransmission or other users can increase the bill. Switching off Prefer 60 fps helps reduce traffic.

Estimated provider cost for every two-party row is US$0 for direct calls and US$0 if relayed entirely inside a fresh 1,000 GB allowance, assuming no other usage. Mobile carrier data charges are separate. Cloudflare combines SFU, MoQ Relay and TURN usage and bills US$0.05 per GB above that allowance. With 1,200 GB combined the estimated overage is US$10 before tax. STUN is free. Rendering resolution and uplink bitrate are targets, not guarantees. Hardware, loss and thermal limits lower quality. At 6 hours daily a single user's 720p30 traffic could average about 9.6 GB each day.

Group calls use a mesh. For n participants, each phone has up to n−1 sends and receives. If every link is relayed, multiply two-party egress at the actual sender rate by n(n−1)/2. Even at a 0.364 Mbps sender rate with the same overhead, six people at six hours per day can exceed 900 GB/month. Seven can exceed 1,300 GB. Do not enable relay for unrestricted use on a zero-overage budget. The credential rate limit constrains requests, not GB. Use Data saver, limit group video, monitor usage and disable relay for a strict no-spend policy.

No media travels through FCM or Supabase. A direct invitation sends roughly two FCM events per recipient including termination. Credentials are requested once per participant plus every 50 minutes. A daily six-hour call is roughly 540 call-gateway requests/month for two people including push dispatch. Auth and app traffic add overhead. Established two-party calls check the server approximately every 14 seconds per phone, roughly 93,000 checks/month for two phones at 6 hours daily plus setup, retries and history. At 2 KB per response that is about 186 MB before other app traffic. No idle signaling loop. Supabase Free includes 500,000 Edge Function invocations per month and limited shared database and egress quotas. Check the project usage page. These estimates are not a guarantee of free service.

## Rollback

Stop using the APK and end calls. Set TURN_ENABLED to false in Edge Function Secrets. To disable calling globally without deleting messages or history, an administrator can run the following in Supabase SQL Editor. Existing peers should end after signaling fails and the leases expire. To resume replace REVOKE with GRANT and FROM with TO.

```sql
revoke execute on function public.call_command(text,uuid,uuid,jsonb) from authenticated;
```

Do not uninstall or clear storage and do not try to sideload a lower version code. For a device rollback build the last known good source with a higher unused code and the current private signer and lineage. Verify the update in isolation first. Retain backups and verify a chat and attachment locally.

## References checked for this build

- [Cloudflare TURN pricing and accounting](https://developers.cloudflare.com/realtime/turn/faq/) and [server-side credential API](https://developers.cloudflare.com/realtime/turn/generate-credentials/)
- [Supabase quotas](https://supabase.com/pricing) and [production secrets](https://supabase.com/docs/guides/functions/secrets)
- [Android foreground services](https://developer.android.com/develop/background-work/services/fgs/service-types), [CallStyle](https://developer.android.com/develop/ui/views/notifications/call-style), [PiP](https://developer.android.com/develop/ui/views/picture-in-picture) and [FCM priority](https://firebase.google.com/docs/cloud-messaging/android-message-priority)

## v0.36.1 verification · December 2026

Install **meyouww-v0.36.1.apk**, version code 55. The signed file is 99175726 bytes. Its SHA-256 is `31340c80315db8c40c25a8b104d4d36f499f20a446ee07b2983cc22cc6965a01`.

- [All four checks passed](https://github.com/69nightmare/meyouww/actions/runs/49142685768) on the source revision a296059. This includes database and edge tests, the Android unit suite, lint, debug emulator app checks, ARM candidate verification and the native media test.
- [Media test](https://github.com/69nightmare/meyouww/actions/runs/49142685768/job/151171027191) ran twice within one test on Android 15. Each pass required decoded camera frames, two-way frame-rate samples, an Opus codec clock of 48 kHz, sender acceptance of a 60 fps limit, a reaction, mute and teardown. It used a low-resolution emulated camera. **Sustained 60 fps at 720p or 1080p has not been measured on physical devices.** The policy tests exercise supported and unsupported formats, call size, bandwidth changes, data saver, packet loss and heat.
- [Private signing and upgrade checks](https://github.com/69nightmare/meyouww/actions/runs/49144905368/job/151178183894) rebuilt the checked revision, verified both ARM WebRTC libraries, signing certificate and lineage, and tested updating from v0.33.0 and v0.35.0 in separate Android 15 installations. The app launched with the original UID, installation time and notification grant in each case. No public release step ran. The downloaded private archive and APK signature were checked independently.
- The gateway and database deployment are unchanged from the earlier test. TURN is enabled with a dedicated server credential. The existing Firebase messaging account is unchanged. An end-to-end relay call, physical audio quality and the remaining phone checks below are still unverified.

## Previous build 0.36.0 · verification on 13 December 2026

The superseded private file was `meyouww-v0.36.0.apk` (99,159,342 bytes). Its SHA-256 is `96a9b69104c19dfddc4a7a80bea8e59489a678eddb17f29d558d696bbd8805cc`. Only the test source tag and branch are public. The signing run uploaded an encrypted archive for private delivery.

| Check | Outcome |
|---|---|
| [Backend](https://github.com/69nightmare/meyouww/actions/runs/49137308276/job/151153960256) | Passed 410 database assertions and 24 Deno tests, type checks, bundle consistency and portal checks |
| [Android](https://github.com/69nightmare/meyouww/actions/runs/49137308276/job/151153960581) | Unit tests, lint, debug packaging and API 35 smoke checks passed. The emulator had no Google account. Tapping sign-in only tests the entry path. |
| [Native media](https://github.com/69nightmare/meyouww/actions/runs/49137308276/job/151153960507) | Passed a repeated two-peer test in one Android 15 emulator with decoded camera frames, data channel reactions, mute and teardown. Does not establish physical two-way sound quality. |
| [Production candidate](https://github.com/69nightmare/meyouww/actions/runs/49137308276/job/151153960587) | Verified compiled classes, package, version, minimum SDK, non-debuggable manifest and size. Pinned the unsigned APK by SHA-256 for signing. |
| Branch signing | Blocked before execution by the repository tag protection rule. This is why the aggregate validation run is red. No protection was changed. |
| [Private tag verification](https://github.com/69nightmare/meyouww/actions/runs/49141103769) | Passed under the protected signing environment. Verified APK v3 and certificate lineage. Updated v0.33.0 and v0.35.0 independently on Android 15. Both retained UID, first install time and notification grant and launched. Verified the downloaded APK signature, signed content digest, checksum and both ARM WebRTC libraries independently. |
| Supabase | Applied migration 20261213170946 and deployed call-gateway. Checked access controls on the three tables, anonymous denial, cleanup scheduling and unauthenticated gateway denial. No live accounts were called. |
| External setup | A dedicated TURN key was stored in Supabase. Secret names alone do not prove relay connectivity. Check the connection type during a test call. |
| Pending physical tests | Signed-in Google sessions, existing real chats and attachments, incoming locked-screen FCM, relay, multi-device group calls, audio routes, screen capture, long calls, thermal behavior and network changes need the device checks below. |

## Test protocol for two phones and a group

Use consenting test accounts A and B with an accepted friendship. Add C to a test group for group checks. Install the same build on every phone. Save a non-sensitive test photo and message before upgrading. Keep screen recordings and credentials private. Log Android version, app version, network type, direct or relay status, duration and observed behavior. Do not paste SDP, tokens, IPs or other private logs into bug reports.

| ID | What to do | Expected result |
|---|---|---|
| 1 | Voice on the same Wi-Fi | Clear two-way sound, no long echo |
| 2 | Video on the same Wi-Fi | Remote motion and audio in both directions |
| 3 | Different Wi-Fi networks | Direct or relayed connection shown |
| 4 | One phone on Wi-Fi, one on mobile | Answer and hear both ways |
| 5 | Both on mobile, preferably different carriers | Connect and stay stable |
| 6 | Enable relay in a controlled network test that prevents direct traffic | Both phones show Relayed and can talk |
| 7 | Invite while B is in chat | Visible invitation and real ringing acknowledgement |
| 8 | Invite with B on Home | User-visible notification and answer controls |
| 9 | Lock B, switch screen off, invite | Notification or permitted lock-screen UI, no capture before consent |
| 10 | Remove B from Recents and invite | Check actual manufacturer behavior and record restrictions |
| 11 | Cancel before B answers and tap an old notification | Stop ringing, no stale call |
| 12 | B declines | A sees decline and both return to chat |
| 13 | Let ring for 45 seconds | One missed entry and no stuck alert |
| 14 | Both dial simultaneously and double tap | Only one active room |
| 15 | Mute and unmute on both phones | Remote cannot hear muted audio, correct indicator |
| 16 | Switch front and rear cameras | Correct orientation and local front mirror |
| 17 | Turn off camera, re-enable it, request video from voice | No video before agreement and local action |
| 18 | Pair Bluetooth headset and disconnect mid-call | Hearing and mic recover correctly |
| 19 | Attach and remove a wired headset | Route follows the device |
| 20 | Choose speaker then earpiece and interrupt with a cellular call | Respect audio focus and restore route on exit |
| 21 | Press Home then return, minimize to chat | PiP on supported devices, text while talking |
| 22 | Decline then grant screen capture, rotate, stop from notification | No sharing on refusal, correct screen, camera restored |
| 23 | Switch Wi-Fi to mobile and back | Observe ICE recovery and no duplicate history |
| 24 | Disable network for ten seconds | Reconnecting, UI responsive |
| 25 | Restore network then test extended outage | Recover or end safely when timeout expires |
| 26 | Constrain bandwidth | Lower video quality before audio degrades |
| 27 | Rotate phones, test small screens, larger fonts and tablet | Readable and reachable controls |
| 28 | Background and foreground several times | No duplicate notification or second media instance |
| 29 | Deny mic, camera and notifications separately | No unauthorized capture, actionable settings guidance |
| 30 | End from shade and relaunch | No lingering capture indicator, stale actions ineffective |
| 31 | Open call cards on A and B and call back | One shared call ID and correct directions |
| 32 | Make 20 back-to-back calls | Every call can acquire media and release it again |
| 33 | Try a 2–6 hour call and review traffic, heat and battery | No artificial duration cutoff, observe credential refresh |
| 34 | Expire the test session or sign out | No continued signaling after authorization loss |
| 35 | Test a stranger, a blocked friend and a removed group member | All denied where applicable |
| 36 | Update separate test installations from v0.33 and v0.35 | Update prompt, same install identity and data |
| 37 | Verify Google sign-in and age consent after update | Same account and session |
| 38 | Open the saved chat, media and calendar offline | Preserved local content |
| 39 | Compare battery, camera dot and process memory before and after calls | No active capture or growing resources after hang-up |
| 40 | Exercise messages, stickers, drawing, wallpapers, backups, alarms and themes | No regressions |
| 41 | A calls group with B and C, B declines, C accepts | Both available members get invitations, B cannot end C's call |
| 42 | All accept, react, mute and leave independently | Peer audio/video and reactions reach the right participants |

To check 60 fps, use phones supporting 1080p60 for regular Camera2 sessions. In good light, compare both phones' sending and receiving readings for 60 seconds, record the typical rate and resolution and repeat after switching cameras. Repeat at 720p with Balanced selected. Restrict the uplink, confirm that speech stays intelligible and restore it to check recovery. Compare data use in the dashboard. Never mark 60 fps as verified solely from the quality setting.

Repeat critical checks on Android 12–16 and newer supported devices. A force-stopped app generally needs a manual reopen. Notification permission, Do Not Disturb, restricted full-screen access, lock-screen privacy settings, network availability and OEM battery managers can limit ringing. Opening the app rechecks pending invitations. A push is not proof a person saw a call.

## Limits for testers

- Do not infer production reliability from emulator runs. Two physical phones and a third group member are required to validate live calls. Large groups have quadratic bandwidth and CPU costs without an SFU. There is no measured safe maximum for simultaneous video.
- There is no independent participant-key verification for calls. Use only with trusted people. Screen sharing replaces the sender's camera, not a separately transmitted stream. The data counter is based on the current ICE candidate pair and can reset on handover. It is not a billing meter.
- Android may prevent heads-up or full-screen alerts. Delayed or dropped push messages, killed processes and older app versions can prevent immediate call updates. Call history refreshes from the server when the chat opens or call state changes. The cards are a separate chat header history, not encrypted messages mixed into the chat timeline.
- Backup, launch, camera, thermal, device-route and permission behavior varies by phone. Verify user-visible behavior before wider distribution.

## Changed files relative to v0.35.0

A means added. M means modified.

```text
M	.github/workflows/release-apk.yml
M	app/build.gradle.kts
M	app/src/main/kotlin/com/meyouww/app/MainActivity.kt
A	core/calls/build.gradle.kts
A	core/calls/src/androidTest/kotlin/com/meyouww/core/calls/MediaTest.kt
A	core/calls/src/main/AndroidManifest.xml
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallActivity.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallAudio.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallManager.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallMedia.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallMesh.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallNotifications.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallRepository.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/CallScreen.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/ChatCalls.kt
A	core/calls/src/main/kotlin/com/meyouww/core/calls/PeerLink.kt
A	core/calls/src/test/kotlin/com/meyouww/core/calls/CallPolicyTest.kt
M	core/designsystem/src/main/kotlin/com/meyouww/core/designsystem/component/SkyIcons.kt
M	core/notifications/build.gradle.kts
M	core/notifications/src/main/kotlin/com/meyouww/core/notifications/push/MeyouwwMessagingService.kt
M	feature/chat/build.gradle.kts
M	feature/chat/src/main/kotlin/com/meyouww/feature/chat/ChatScreen.kt
M	feature/chat/src/main/kotlin/com/meyouww/feature/chat/SkyChat.kt
M	feature/settings/build.gradle.kts
M	feature/settings/src/main/kotlin/com/meyouww/feature/settings/SettingsScreen.kt
M	settings.gradle.kts
A	supabase/bundled/call-gateway.ts
M	supabase/config.toml
A	supabase/functions/call-gateway/index.ts
A	supabase/migrations/20261213170946_calls.sql
A	supabase/tests/database/23_calls.test.sql
A	docs/CALLS.md
M	docs/legal/PRIVACY.md
M	docs/STATUS.md
```
