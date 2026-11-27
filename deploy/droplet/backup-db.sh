#!/usr/bin/env bash
# Dumps the MiniPay schema from Supabase to backups/minipay-YYYYmmdd-HHMM.sql.gz and keeps the last 14.
# Uses a throwaway postgres:17 container for pg_dump (same major version as Supabase), so nothing is installed.
# Schedule it nightly at 02:30:   crontab -e   then add:
#   30 2 * * * /opt/minipay/deploy/droplet/backup-db.sh >> /var/log/minipay-backup.log 2>&1
set -euo pipefail
cd "$(dirname "$0")"
set -a; . ./.env; set +a
mkdir -p backups
file="backups/minipay-$(date +%Y%m%d-%H%M).sql.gz"
docker run --rm postgres:17-alpine pg_dump "$PG_DUMP_URL" --schema="${DB_SCHEMA:-minipay}" --no-owner | gzip > "$file"
ls -1t backups/minipay-*.sql.gz | tail -n +15 | xargs -r rm --
echo "$(date -Is) backup written: $file ($(du -h "$file" | cut -f1))"
