#!/bin/sh
# Runs on the EC2 server every 5 minutes (cron). Checks that the disk and memory
# are healthy and every container is up, and only then pings healthchecks.io.
# When the ping stops (a failed check, or the server itself is down),
# healthchecks.io sends the alert. Nothing leaves the server except the ping.
#
# Install:  put the ping URL in /home/ubuntu/.healthcheck-url, then
#   chmod +x scripts/server-health-ping.sh
#   crontab: */5 * * * * /home/ubuntu/app/scripts/server-health-ping.sh
set -u
URL_FILE="${HEALTHCHECK_URL_FILE:-/home/ubuntu/.healthcheck-url}"
[ -r "$URL_FILE" ] || exit 0
URL=$(cat "$URL_FILE")

DISK_USED=$(df / | awk 'NR==2 {gsub("%","",$5); print $5}')
MEM_AVAILABLE_MB=$(free -m | awk '/^Mem:/ {print $7}')
UNHEALTHY=$(docker ps --filter health=unhealthy -q | wc -l)
RUNNING=$(docker ps -q | wc -l)

if [ "$DISK_USED" -lt 85 ] && [ "$MEM_AVAILABLE_MB" -gt 60 ] && [ "$UNHEALTHY" -eq 0 ] && [ "$RUNNING" -ge 6 ]; then
    curl -fsS -m 10 --retry 2 -o /dev/null "$URL"
else
    curl -fsS -m 10 --retry 2 -o /dev/null "$URL/fail" \
        --data-raw "disk=${DISK_USED}% mem_available=${MEM_AVAILABLE_MB}MB unhealthy=${UNHEALTHY} running=${RUNNING}"
fi
