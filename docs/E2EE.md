# End-to-end encryption in meyouww chat

meyouww chats use the **Signal Protocol** through Signal's own library,
[libsignal](https://github.com/signalapp/libsignal) (`org.signal:libsignal-android` 0.86.5,
AGPL-3.0). meyouww does not implement any cryptography itself.

## What is protected

| | Who can read it |
|---|---|
| Message text, stickers, replies, reactions, edits, deletions | Only the phones in the chat |
| Delivered / read receipts | Only the phones in the chat (they travel as encrypted messages) |
| Photos, videos, PDFs and Word files sent in a chat | Only the phones in the chat (file encrypted with its own key; the key travels inside the Signal message) |
| Safety numbers | Computed on each phone from both identity keys |

Messages are encrypted per recipient phone with the Double Ratchet. New chats start with
PQXDH: each phone publishes an elliptic-curve signed prekey **and** a Kyber-1024 prekey, so
the first message is also protected against future quantum computers.

## What the server sees

The server is untrusted for content but still learns:

- who chats with whom, and when;
- how many messages, and their approximate sizes (plaintext is padded to 160-byte blocks
  before encryption, as Signal does, to blur this);
- which phones belong to an account and their push tokens;
- public keys (identity key, signed prekeys, one-time prekeys).

Ciphertext is deleted as soon as the recipient phone acknowledges it, and after 7 days
if it never does.

For files it also sees the encrypted file's size (within the 25 MB limit) while it waits
in the private `chat-media` bucket.

## Keys and storage

- Each phone has its own **identity key pair**, created on first use. The private key never
  leaves the phone.
- Private keys, sessions and decrypted messages live in a **SQLCipher** database
  (`meyouww_chat.db`). Its 32-byte passphrase is stored encrypted by a Tink key held in
  Android Keystore, and is excluded from backups.
- The phone publishes 50 one-time EC prekeys and 50 one-time Kyber prekeys at a time and
  tops them up when fewer than 15 remain. A Kyber "last resort" key covers the gap if they
  run out. The signed prekey rotates every 30 days.
- If another account signs in on the same phone, the previous account's keys and chats are
  wiped first.

## Trust and verification

- **Trust on first use.** The first identity key seen for a friend's phone is accepted.
- If it later changes (reinstall, new phone), the message still arrives, the chat shows
  "Riya's safety number changed", and any earlier verification is cleared.
- **Safety numbers.** Each chat has a 60-digit number (libsignal's
  `NumericFingerprintGenerator`, 5200 iterations, version 2, using account IDs). Compare it
  aloud, or scan the other phone's QR code to mark the chat as verified.

## Delivery

1. The sender claims one prekey bundle per recipient phone (one-time keys are removed as
   they are handed out) and starts a session with any phone it has none for. libsignal
   checks the signatures on the signed prekey and the Kyber key.
2. The message is encrypted once per recipient phone and sent with `send_message`. The
   server requires a copy for **every** active phone of the recipient, so a newly added
   phone can't silently miss messages.
3. The server stores the ciphertext and pushes `{type: "message", conversation_id}`. The
   push carries no content; a generic "New message" notification is shown even if the
   app was stopped.
4. The recipient phone fetches, decrypts, stores and acknowledges. The server deletes the
   ciphertext.

## Files (photos, videos, PDFs, Word documents)

1. The sending phone prepares the file: photos are turned upright, shrunk to 2048 px and
   re-saved as JPEG, which drops their metadata (location, camera); videos, PDFs and Word
   files (.docx, .doc) are sent as they are, up to 25 MB.
2. It encrypts the file with **AES-256-GCM** under a fresh random 256-bit key and a random
   96-bit nonce, and uploads only that ciphertext to `chat-media/<sender>/<chat>/<message>`.
   Storage rules let only the two people in that chat upload, read or delete there.
3. The key, the ciphertext's SHA-256, the file name, type, size and a tiny preview picture
   travel inside the normal Signal-encrypted message.
4. The receiving phone downloads the blob, checks the SHA-256, decrypts it (GCM's tag also
   rejects any change), keeps the plain file in app-private storage and deletes the server
   copy. Anything never fetched is deleted by the server after 7 days.
5. Files leave the app only when you choose: Open (a one-off read grant to the app you
   pick) or Save to phone (Pictures, Movies or Download › meyouww).

## Time together

Two friends who both switch it on see how long, and on which dates, their phones were within about 50 metres of each
other. The server must be able to say "together" without learning a place:

- Both phones work out the same key: X25519 between their two identity keys, then HKDF-SHA256 for this purpose only
  (`TogetherKeys`). The server has only the public keys.
- The world is laid out in squares of about ten metres. A phone sends `HMAC-SHA256(key, slot | x | y)`, cut to 128 bits,
  for its own square, and the same for every square within 50 metres (`TogetherGrid`). The slot is the current quarter of
  an hour, so the same place looks different each time, and to each friend.
- The server compares one phone's own tag with the other's list. It keeps the start and end of a match, and deletes the
  tags within hours.

What the server does learn: who counts time with whom, when they are together, and since when a phone has lain still (so
that a night counts although sleeping phones look rarely). As with chats, a server that handed out false public keys could
break this; compare safety numbers to rule that out. A friend's phone knows the shared key too, but the server never gives
it your tags.

## Known limits

- Your **own** other phones get copies of what you send, sealed with their device keys like
  the copies for browsers. Those copies don't have Signal's forward secrecy.
- The server knows when a chat last arrived at and was last read by each person (two times
  per person and chat, for the delivery lights), never which words.
- Group chats are not built yet.
- Wallpapers and doodles sent to a friend's screen are **not** end-to-end encrypted yet.
  They are stored privately (only the sender and recipient can read them, over HTTPS), but
  the server could read them. Encrypting them, and signing wallpaper commands, are planned
  next (brief §10.4, §11.8).
- Message notifications show the sender's name and text in the shade and, by the owner's
  choice since v0.15.1, on the lock screen too (Android's "hide sensitive content" setting
  still applies).
- Video files keep their own metadata (which can include a location); only photos are
  re-saved without it.

## Licence

Because meyouww links libsignal (AGPL-3.0), meyouww is distributed under the
**GNU Affero General Public License v3.0** (see `LICENSE`). The full source is public at
https://github.com/69nightmare/meyouww.
