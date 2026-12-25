#!/bin/sh
# Starts the database and the app with made-up data. Open http://localhost:8096
cd "$(dirname "$0")" || exit 1
if nc -z localhost 8096 2>/dev/null; then
  echo "Port 8096 is in use, so the app is probably already running. Open http://localhost:8096"
  exit 1
fi
docker compose up -d --wait || exit 1
exec mvn -q spring-boot:run
