#!/bin/bash
# Stops School Management and its own containers (PostgreSQL), and frees their memory.
# Only touches programs started from this folder. No data is deleted.
cd "$(dirname "$0")" || exit 1
ROOT="$(pwd -P)"
PIDS=""
for PID in $( { lsof -nP -t -iTCP:8096 -sTCP:LISTEN; pgrep -f "/java .*(spring-boot:run|dev\.school\.SchoolApplication)"; } 2>/dev/null | sort -un); do
  DIR="$(lsof -a -p "$PID" -d cwd -Fn 2>/dev/null | sed -n 's/^n//p')"
  if [ "$DIR" = "$ROOT" ]; then PIDS="$PIDS $PID"; fi
done
if [ -n "$PIDS" ]; then
  # Ask politely, never force, so work in progress can finish.
  kill $PIDS 2>/dev/null
  for _ in $(seq 90); do
    kill -0 $PIDS 2>/dev/null || break
    sleep 0.5
  done
  if kill -0 $PIDS 2>/dev/null; then echo "Still running after 45 seconds:$PIDS"; exit 1; fi
fi
# The app goes first, so it can still save. If Docker is off, its containers are too.
CONTAINERS="$(docker compose ps -q --status running 2>/dev/null)"
if [ -n "$CONTAINERS" ]; then docker compose stop || exit 1; fi
if [ -n "$PIDS$CONTAINERS" ]; then echo "School Management is stopped."; else echo "School Management is not running."; fi
