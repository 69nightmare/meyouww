# Meyouww privacy notice

Updated 11 December 2026. Meyouww is an Android app for adults to chat, share plans, and choose what friends or partners may do on their phones. This notice covers the GitHub test app and the production app. Features and controls depend on the installed version.

## Your information and who receives it

| Feature | Information used and purpose | Access |
|---|---|---|
| Account and age | Email, account ID, username, display name, optional profile picture, birth year, adult confirmation and optional gender. With permission the phone reads Google birthday information, which can include a full date, for the age check. The account age record stores the year and confirmation. | Google handles Google sign-in and authorized profile access. Supabase hosts the account. The email delivery provider handles verification codes. Friends can see your profile card. Eligibility and relationship events can allow people to infer gender. |
| Private and group chats | Text, voice messages recorded when you press record, stickers, drawings, files, replies and reactions are encrypted for recipient devices. Microphone permission enables voice recording. | The server handles encrypted envelopes, attachment ciphertext, delivery timing, approximate sizes, device identifiers, conversation and group membership. Participants can read, save or export the content they receive. |
| Chat backups | If enabled, your phone encrypts chat history and optional media and sends it to a private app folder in your Google Drive. Supabase stores your account recovery key. | Restore needs access to your meyouww account and the relevant Drive account. Media already uploaded can remain after you turn off future uploads. |
| Wallpapers and doodles sent as wallpapers | The image, sender, recipient, delivery status, history and reactions support remote wallpaper changes and undo. | Supabase stores the image behind access controls. The service can read wallpaper images. A phone may keep a history or undo copy and its currently applied wallpaper. |
| Friends, presence and partners | Friendship and partner labels, membership, invitations, blocks, last seen, typing and whether a shared conversation is open support social features. | Eligible friends see presence. When two women become partners, the inviter’s existing boyfriend, if eligible, is notified after acceptance. That activity identifies the inviter. |
| Cycle tracking | Dates you mark, cycle and period length, who marked a day, and the partner you choose to share with. | Supabase stores these records. Sharing is off until enabled. A chosen eligible partner can see dates. In the production app, editing is a separate permission. Previously granted sharing included editing. You can stop sharing and delete your cycle data in Space. |
| Plans, alarms and device controls | Events, invitations, alarm details, allowed contacts, device capabilities and remote ringer or wallpaper commands. | Supabase coordinates delivery. Recipients and eligible participants see the details they need. Use the contact’s permission settings to review or revoke access. |
| Delivery and updates | Installation ID, device and Android information, app version, FCM token, notification and background settings, and delivery diagnostics. | Supabase hosts the backend in Mumbai. Google Firebase Cloud Messaging delivers tokens, routing identifiers, event types and generic notification information. The phone can then show richer details. GitHub hosts app downloads and update checks. |
| Link previews | If your version generates previews, the sender’s phone requests the shared page and may request its image. | The website and image host can receive your IP address and request information. In the production build, enable this in chat settings if wanted. |
| Privacy requests | Account identity, request type, optional details, time and receipt. | The operator uses the private request queue and contacts the verified account email as needed. Do not include passwords or chat contents. |

Meyouww uses app-private storage, an encrypted chat database and an encrypted sign-in session. Received attachments may be decrypted to files in app-private storage. Sending a file to another app or saving it to a shared folder creates another copy. A recipient's phone, an unlocked device, a notification or an exported copy can reveal content. Chat end-to-end encryption does not extend to every feature in this notice.

## Retention and your controls

The chat service removes ciphertext that the receiving phone acknowledges. Database cleanup targets undelivered envelopes older than seven days. Remote media has additional cleanup after delivery or expiry. Cleanup and offline devices can delay removal. Account, relationship and calendar records support ongoing features. Turning off an upload or a notification does not itself erase existing copies.

- Use contact settings to block someone or change device permissions. Android settings control notification visibility. The old test release can display detailed previews on the lock screen.
- Use **Delete my cycle data** to erase your tracker, or turn sharing off to stop future authorized access.
- Removing a wallpaper from one or both histories hides that entry. The applied wallpaper, files someone saved and delivery records have separate lifetimes.
- In the production build, **Settings → Chats and backup → Delete Drive backup** removes the app's backup files from the chosen Google Drive and disables nightly backup on that phone. Check other phones where you enabled backups.
- To request account deletion, a personal-data export or privacy assistance, use the private form below from a browser. Verify the email used for your account and keep your receipt. Account deletion is an operator-reviewed request. Submission itself does not erase content. The operator verifies ownership before releasing data or erasing the account. Recipients retain their own copies of messages they received. Google Drive backups require separate removal by their owner.

[Open the private account and privacy request form](https://69nightmare.github.io/meyouww/privacy/)
