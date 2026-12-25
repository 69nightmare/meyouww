#!/usr/bin/env bash
# Puts a backup into a database that already has meyouww's tables (its migrations) and nobody's data.
#   ./restore.sh meyouww-2026-12-27.age meyouww-backup-key.txt
# Needs the PG* variables of the NEW database, pg_restore, psql and age.
set -euo pipefail
file=${1:?the backup}; key=${2:?the private key file}
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
umask 077
age --decrypt --identity "$key" "$file" | tar -C "$work" -xzf -
echo "This backup was made at schema version $(cat "$work/schema-version.txt")."
[ "$(psql -Atc 'select count(*) from auth.users')" = 0 ] || { echo "This database already has accounts. Restore into a new, empty one."; exit 1; }
{
  # All of it or none of it. Triggers rest meanwhile, so nobody is notified and nothing is made twice.
  echo "begin; set local session_replication_role = replica;"
  # The migrations put a few word lists in; the backup has them as well.
  pg_restore --list "$work/data.dump" | sed -nE 's/.* TABLE DATA ([a-z_]+) ([a-z_0-9]+) .*/truncate table \1.\2 cascade;/p'
  # pg_restore writes its own settings first; one of them empties the search path, which is what we want.
  pg_restore --data-only --no-owner --no-privileges --file=- "$work/accounts.dump"
  pg_restore --data-only --no-owner --no-privileges --file=- "$work/data.dump"
  echo "commit;"
} | grep -vE '^SET transaction_timeout' | psql -v ON_ERROR_STOP=1 -q -o /dev/null
echo "Restored $(psql -Atc 'select count(*) from auth.users') accounts."
