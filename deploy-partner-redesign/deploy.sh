#!/bin/bash
# Partner console redesign (c62e8a9), honest list summaries (909ed54), honest GameHub pages (ce5bf9e), Day bookings rebuilt (a948d85 — page + view + VenueDayGrid only; prod keeps its own PartnerController).
# Run ON THE VPS as root, after copying partner-redesign.tgz + deploy.list to /tmp.
# Every file in the bundle matched prod's copy before these commits, so this
# only swaps the 48 files in deploy.list. Rollback: see the path printed first.
# The old views these commits deleted are left on the server; nothing uses them.
set -euo pipefail
cd /var/www/haraan
TS=$(date -u +%Y%m%d-%H%M%S)

EXIST=$(while read -r f; do [ -f "$f" ] && echo "$f"; done < /tmp/deploy.list)
tar czf "/root/haraan-rollback-partner-redesign-$TS.tgz" $EXIST
echo "rollback: tar xzf /root/haraan-rollback-partner-redesign-$TS.tgz -C /var/www/haraan"

tar xzf /tmp/partner-redesign.tgz --no-same-owner --no-overwrite-dir
while read -r f; do chown root:root "$f"; chmod 644 "$f"; done < /tmp/deploy.list
for d in public/css/partner public/js/partner public/images/partner resources/views/components/partner app/Filament/Clusters/GameHub/Concerns; do
    chown root:root "$d"; chmod 755 "$d"
done

as_www() { sudo -u www-data env HOME=/tmp XDG_CONFIG_HOME=/tmp php artisan "$@"; }
as_www view:clear
as_www filament:cache-components     # the partner panel now discovers its widgets
as_www route:list --path=partner > /dev/null && echo "routes resolve"
systemctl reload php8.3-fpm

for u in /partner/login /control/login /api/config /css/partner/console.css /js/partner/feel.js /images/partner/empty-desk.svg; do
    printf '%s %s\n' "$(curl -s -o /dev/null -w '%{http_code}' "https://haraan.app$u")" "$u"
done
echo DONE
