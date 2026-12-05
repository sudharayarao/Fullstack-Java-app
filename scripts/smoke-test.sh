#!/usr/bin/env sh
# End-to-end smoke test: drives the running stack through the Node.js UI
# server, exactly like the browser does (UI -> /api proxy -> Spring Boot -> MySQL).
#
#   ./start.sh && ./scripts/smoke-test.sh
#
# Needs: curl. Exit code 0 = every check passed.
set -u
BASE="${BASE_URL:-http://localhost:4200}"
API="$BASE/api/contacts"
JSON='Content-Type: application/json'
PASS=0; FAIL=0

check() { # check <description> <expected> <actual>
  if [ "$2" = "$3" ]; then PASS=$((PASS+1)); echo "  ok    $1"
  else FAIL=$((FAIL+1)); echo "  FAIL  $1 (expected $2, got $3)"; fi
}
status() { curl -s -o /dev/null -w '%{http_code}' "$@"; }
body()   { curl -s "$@"; }

echo "Smoke test against $BASE"
EMAIL="smoke.$(date +%s)@example.com"

check "UI page loads"                 200 "$(status "$BASE/")"
check "list contacts"                 200 "$(status "$API")"
check "API health is UP"              200 "$(status "${API_HEALTH_URL:-http://localhost:8080/actuator/health}")"

CREATED=$(body -X POST "$API" -H "$JSON" \
  -d "{\"firstName\":\"  smoke \",\"lastName\":\"test\",\"email\":\" $(echo "$EMAIL" | tr a-z A-Z) \",\"phone\":\"(512) 555-0199\"}")
ID=$(echo "$CREATED" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')
check "create returns an id"          yes "$( [ -n "$ID" ] && echo yes || echo no )"
check "name is tidied"                yes "$(echo "$CREATED" | grep -q '"fullName":"Smoke Test"' && echo yes || echo no)"
check "email is lower-cased"          yes "$(echo "$CREATED" | grep -q "\"email\":\"$EMAIL\"" && echo yes || echo no)"
check "phone is normalised"           yes "$(echo "$CREATED" | grep -q '"phone":"+15125550199"' && echo yes || echo no)"

check "duplicate email -> 409"        409 "$(status -X POST "$API" -H "$JSON" \
  -d "{\"firstName\":\"A\",\"lastName\":\"B\",\"email\":\"$EMAIL\",\"phone\":\"5125550100\"}")"
check "invalid input -> 400"          400 "$(status -X POST "$API" -H "$JSON" \
  -d '{"firstName":"","lastName":"B","email":"nope","phone":"x"}')"
check "short phone -> 400"            400 "$(status -X POST "$API" -H "$JSON" \
  -d '{"firstName":"A","lastName":"B","email":"short.phone@example.com","phone":"555-0101"}')"

check "update -> 200"                 200 "$(status -X PUT "$API/$ID" -H "$JSON" \
  -d "{\"firstName\":\"Smoke\",\"lastName\":\"Tested\",\"email\":\"$EMAIL\",\"phone\":\"+44 20 7946 0958\"}")"
check "search finds the update"       yes "$(body "$API?q=tested" | grep -q '"lastName":"Tested"' && echo yes || echo no)"
check "delete -> 204"                 204 "$(status -X DELETE "$API/$ID")"
check "deleted contact -> 404"        404 "$(status "$API/$ID")"

echo "$PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
