#!/usr/bin/env bash
# Copies meyouww's data, checks the copy, and encrypts it for the key in key.pub. Only the matching private key, which is
# never in this repository, can open it. Needs the PG* variables of the database, pg_dump and age.
set -euo pipefail
cd "$(dirname "$0")"
out=${1:?where to put the backup}
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
umask 077
# What a person would miss. Left out: counters and logs, passing call signals, the server's own settings, push addresses
# (phones send theirs again), and everyone's sign-in sessions (they sign in again).
pg_dump --data-only --format=custom --no-owner --no-privileges \
  --schema=public --schema=private --schema=web_rooms \
  --exclude-table=private.settings --exclude-table=private.rate_limit_counters --exclude-table=private.push_log \
  --exclude-table=private.call_signal --exclude-table=private.call_relay --exclude-table=private.ended_sessions \
  --exclude-table=private.web_push --exclude-table=public.push_tokens --exclude-table=public.delivery_tests \
  --exclude-table=web_rooms.approvals \
  --file="$work/data.dump"
pg_dump --data-only --format=custom --no-owner --no-privileges --table=auth.users --table=auth.identities --file="$work/accounts.dump"
# A copy that can't be read, or has nothing in it, must not pass for a backup.
for t in profiles devices friendships conversations events alarms cycle_days cycle_settings cycle_logs; do
  pg_restore --list "$work/data.dump" | grep -q "TABLE DATA public $t " || { echo "The copy has no $t"; exit 1; }
done
rows() { pg_restore --data-only --table="$2" --file=- "$1" | awk '/^COPY /{on=1;next} /^\\\.$/{on=0} on{n++} END{print n+0}'; }
people=$(rows "$work/accounts.dump" users); profiles=$(rows "$work/data.dump" profiles)
[ "$people" -gt 0 ] && [ "$profiles" -gt 0 ] || { echo "The copy is empty"; exit 1; }
[ "$people" = "$(psql -Atc 'select count(*) from auth.users')" ] || { echo "Not every account is in the copy"; exit 1; }
psql -Atc "select max(version) from supabase_migrations.schema_migrations" > "$work/schema-version.txt" 2>/dev/null || echo unknown > "$work/schema-version.txt"
tar -C "$work" -czf - data.dump accounts.dump schema-version.txt | age --encrypt --recipients-file key.pub --output "$out"
[ "$(head -c 21 "$out")" = "age-encryption.org/v1" ] || { echo "It was not encrypted"; exit 1; }
# Counts only: nothing about anyone.
echo "Backed up $people accounts, $(wc -c < "$out") bytes, encrypted."
