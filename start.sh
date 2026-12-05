#!/usr/bin/env sh
# One-step start for macOS / Linux / Git Bash:  ./start.sh
# Builds the three images, starts MySQL -> Spring Boot -> Node.js in order,
# and waits until every health check passes.
set -e
cd "$(dirname "$0")"

if ! docker info >/dev/null 2>&1; then
  echo "Docker is not running. Start Docker Desktop (or the Docker service) and try again."
  exit 1
fi

echo "Building and starting MySQL, Spring Boot and the Node.js UI server..."
docker compose up --build --detach --wait

echo ""
echo "  App (Angular UI):  http://localhost:4200"
echo "  REST API:          http://localhost:8080/api/contacts"
echo "  API health:        http://localhost:8080/actuator/health"
echo "  MySQL:             localhost:3307  (user contacts / password contacts)"
echo ""
echo "  Logs:  docker compose logs -f      Stop:  ./stop.sh"

# Open the browser when we can.
if command -v open >/dev/null 2>&1; then open http://localhost:4200
elif command -v xdg-open >/dev/null 2>&1; then xdg-open http://localhost:4200 >/dev/null 2>&1 || true
elif command -v start >/dev/null 2>&1; then start http://localhost:4200
fi
