#!/usr/bin/env sh
# Stops and removes the containers. Add -v to also delete the MySQL data:  ./stop.sh -v
cd "$(dirname "$0")"
docker compose down "$@"
