#!/bin/sh
# Used only while the Docker image is built; see "training" in the Dockerfile.
set -eu
secret() { head -c 48 /dev/urandom | base64 | tr -d '\n'; }
mkdir -p /run/postgresql /tmp/pg
chown -R postgres:postgres /run/postgresql /tmp/pg
su postgres -c "initdb -D /tmp/pg -A trust >/dev/null && pg_ctl -D /tmp/pg -o '-c listen_addresses=127.0.0.1 -c fsync=off' -w start >/dev/null"

export SPRING_PROFILES_ACTIVE=postgres SERVER_ADDRESS=127.0.0.1 SERVER_PORT=8099 GRANDAZURE_DEMO_ENABLED=true
export GRANDAZURE_DB_URL='jdbc:postgresql://127.0.0.1:5432/postgres?sslmode=disable' GRANDAZURE_DB_USER=postgres GRANDAZURE_DB_PASSWORD=unused GRANDAZURE_DB_MIGRATE=true
GRANDAZURE_JWT_SECRET=$(secret); export GRANDAZURE_JWT_SECRET
java -XX:ArchiveClassesAtExit=/app/classes.jsa -Djava.awt.headless=true -jar /app/grand-azure-backend.jar >/tmp/train.log 2>&1 &
server=$!
api=http://127.0.0.1:8099
ask() { wget -q -T 60 -O - "$@"; }
i=0
until ask $api/actuator/health/readiness >/dev/null 2>&1; do
    i=$((i + 1))
    if [ $i -gt 300 ] || ! kill -0 $server 2>/dev/null; then cat /tmp/train.log; exit 1; fi
    sleep 1
done
# The first things a visitor does after the server has slept.
json='Content-Type: application/json'
ask --header "$json" --post-data '{"accountType":"STAFF","identifier":"nobody","password":"wrong"}' $api/api/v1/auth/login >/dev/null 2>&1 || true
token=$(ask --header "$json" --post-data '{"role":"ADMIN"}' $api/api/v1/demo/session | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
for page in auth/me samples rooms guests bookings operations/folios operations/settings operations/invoice/1; do
    ask --header "Authorization: Bearer $token" "$api/api/v1/demo/$page" >/dev/null
done
kill $server
wait $server || true
test -s /app/classes.jsa
