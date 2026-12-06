#!/usr/bin/env sh
# One-step start in DEBUG mode:  ./start-debug.sh
# Same three containers as ./start.sh, plus debuggers and SQL logging
# (see docker-compose.debug.yml and docs/tutorial/11-debugging-in-docker.md).
set -e
cd "$(dirname "$0")"

if ! docker info >/dev/null 2>&1; then
  echo "Docker is not running. Start Docker Desktop (or the Docker service) and try again."
  exit 1
fi

echo "Building and starting the app in debug mode..."
docker compose -f docker-compose.yml -f docker-compose.debug.yml up --build --detach --wait

echo ""
echo "  App (Angular UI, source maps):  http://localhost:4200"
echo "  Spring Boot debugger (JDWP):    localhost:5005"
echo "  Node.js debugger (inspector):   localhost:9229"
echo "  MySQL:                          localhost:3307  (user contacts / password contacts)"
echo ""
echo "  VS Code: Run and Debug -> \"Debug all tiers (Docker)\""
echo "  SQL from Hibernate:   docker compose logs -f api"
echo "  SQL MySQL received:   docker compose exec db sh -c \"tail -f /tmp/mysql-general.log\""
echo "  Back to normal mode:  ./start.sh        Stop:  ./stop.sh"
