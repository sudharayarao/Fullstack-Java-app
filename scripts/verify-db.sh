#!/usr/bin/env sh
# Verify the database directly, not through the API.
#
#   1. runs database/verify.sql: schema and business-rule checks on every row
#   2. round trip: creates a contact through the API, reads the stored row
#      straight from MySQL, proves the unique email constraint in the database
#      itself, deletes the contact through the API and checks the row is gone
#
#   ./start.sh && ./scripts/verify-db.sh
#
# Uses MySQL Shell (mysqlsh) when it is installed, otherwise the mysql client
# inside the db container. Exit code 0 = every check passed.
set -u
cd "$(dirname "$0")/.."
BASE="${BASE_URL:-http://localhost:4200}"
API="$BASE/api/contacts"
DB_USER="${DB_USERNAME:-contacts}"
DB_PASS="${DB_PASSWORD:-contacts}"
PASS=0; FAIL=0

check() { # check <description> <expected> <actual>
  if [ "$2" = "$3" ]; then PASS=$((PASS+1)); echo "  ok    $1"
  else FAIL=$((FAIL+1)); echo "  FAIL  $1 (expected $2, got $3)"; fi
}

# Find a MySQL client: mysqlsh on the PATH, its default Windows folder, or Docker.
MYSQLSH=$(command -v mysqlsh 2>/dev/null || ls "/c/Program Files/MySQL/MySQL Shell "*/bin/mysqlsh.exe 2>/dev/null | head -1)
if [ -n "$MYSQLSH" ]; then
  echo "Client: MySQL Shell ($MYSQLSH) on 127.0.0.1:3307"
  # sql_raw <statement>: run SQL, print rows and errors; sql: the same without the header row
  sql_raw()   { "$MYSQLSH" --sql --uri "$DB_USER@127.0.0.1:3307/contactsdb" --password="$DB_PASS" --result-format=tabbed -e "$1" 2>&1 | grep -v 'Using a password'; }
  sql()       { sql_raw "$1" | tail -n +2; }
  sql_table() { "$MYSQLSH" --sql --uri "$DB_USER@127.0.0.1:3307/contactsdb" --password="$DB_PASS" --result-format=table -f "$1" 2>&1 | grep -v 'Using a password'; }
else
  echo "Client: mysql inside the db container (install MySQL Shell to use your own client)"
  sql_raw()   { docker compose exec -T db mysql -u"$DB_USER" -p"$DB_PASS" -N -B contactsdb -e "$1" 2>&1 | grep -v 'Using a password'; }
  sql()       { sql_raw "$1"; }
  sql_table() { docker compose exec -T db mysql -u"$DB_USER" -p"$DB_PASS" -t contactsdb < "$1" 2>&1 | grep -v 'Using a password'; }
fi

echo
echo "1. Schema and business-rule checks (database/verify.sql)"
REPORT=$(sql_table database/verify.sql)
echo "$REPORT"
check "every verify.sql check passes"  0 "$(echo "$REPORT" | grep -c 'FAIL')"
check "verify.sql ran all 10 checks"   10 "$(echo "$REPORT" | grep -c 'PASS\|FAIL')"

echo
echo "2. Round trip: API write, database read"
STAMP=$(date +%s)
EMAIL="db.check.$STAMP@example.com"
CREATED=$(curl -s -X POST "$API" -H 'Content-Type: application/json' \
  -d "{\"firstName\":\"  ada  \",\"lastName\":\"de la cruz\",\"email\":\" DB.Check.$STAMP@Example.COM \",\"phone\":\"(512) 555-0142\"}")
ID=$(echo "$CREATED" | sed -n 's/.*"id":\([0-9]*\).*/\1/p')
check "API created the contact"        yes "$( [ -n "$ID" ] && echo yes || echo no )"
ID=${ID:-0}

ROW=$(sql "SELECT CONCAT_WS('|', first_name, last_name, email, phone) FROM contact WHERE id = $ID")
check "row is in MySQL"                1 "$(echo "$ROW" | grep -c '|')"
check "first_name stored tidied"       "Ada"                 "$(echo "$ROW" | cut -d'|' -f1)"
check "last_name stored tidied"        "De La Cruz"          "$(echo "$ROW" | cut -d'|' -f2)"
check "email stored lower-case"        "$EMAIL"              "$(echo "$ROW" | cut -d'|' -f3)"
check "phone stored as +digits"        "+15125550142"        "$(echo "$ROW" | cut -d'|' -f4)"
check "created_at and updated_at set"  1 "$(sql "SELECT COUNT(*) FROM contact WHERE id = $ID AND created_at IS NOT NULL AND updated_at >= created_at")"

DUP=$(sql_raw "INSERT INTO contact (first_name, last_name, email, phone, created_at, updated_at) VALUES ('Copy', 'Cat', '$EMAIL', '+15125550100', NOW(6), NOW(6))")
check "MySQL itself blocks a duplicate email" yes "$(echo "$DUP" | grep -q 'Duplicate entry' && echo yes || echo no)"

check "API delete -> 204"              204 "$(curl -s -o /dev/null -w '%{http_code}' -X DELETE "$API/$ID")"
check "row is gone from MySQL"         0 "$(sql "SELECT COUNT(*) FROM contact WHERE id = $ID OR email = '$EMAIL'")"

echo
echo "$PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
