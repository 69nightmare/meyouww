# meyouww backups

Every night this private repository copies meyouww's database, encrypts it and keeps it for 90 days under
**Actions → Back up meyouww**.

**In it:** accounts, profiles, friends, chats that are waiting for delivery or shared with the website (still end-to-end
encrypted), plans, alarms, cycle dates and diary, call history, Whity.
**Not in it:** profile pictures, sign-in sessions (people sign in again) and the server's own settings. Chats on people's
phones are in their own Google Drive backup.

## The key

A backup opens only with `meyouww-backup-key.txt`. It is not here and nobody can make it again: **without it these backups
are useless, and with it anyone can read them.** Keep it in two safe places, such as a password manager and a USB stick.
Never put it in this repository or in a chat.

## Setting up

Settings → Secrets and variables → Actions → New repository secret. Name `SUPABASE_DB_PASSWORD`, value: the database
password (Supabase → Project Settings → Database). Then Actions → Back up meyouww → Run workflow.

## Restoring

1. Make a new Supabase project and run meyouww's migrations in it (`supabase/migrations` in the app's repository).
2. Download a backup from its run and unzip it.
3. Set `PGHOST`, `PGUSER`, `PGPASSWORD` and `PGDATABASE` for the **new** project and run
   `./restore.sh meyouww-DATE.age meyouww-backup-key.txt`.

It puts back everything or nothing, and refuses a database that already has accounts.
