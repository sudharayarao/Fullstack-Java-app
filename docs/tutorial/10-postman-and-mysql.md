# 10. Postman and a MySQL client

The JUnit tests (Chapter 5) check the code. The smoke test (Chapter 8) checks the running app
from outside. This chapter adds two tools that developers use every day to look **inside** a
running app:

- **Postman** sends requests to the API and checks the answers. You can click through one
  request at a time, or run the whole collection as a test suite.
- **A MySQL client** reads the database directly, so you can see what was really stored,
  not just what the API says it stored.

```
 Postman ──HTTP──▶ Node.js :4200 ──/api──▶ Spring Boot :8080 ──JDBC──▶ MySQL :3307 ◀── MySQL Shell
   "what did the API answer?"                                          "what is really in the table?"
```

Start the app first: `./start.sh` (or `.\start.ps1` on Windows).

## Step 1: install the tools

On Windows, `winget` installs both from their publishers:

```powershell
winget install --id Postman.Postman --exact
winget install --id Oracle.MySQLShell --exact
```

On macOS: `brew install --cask postman` and `brew install mysql-shell`.
On Linux: Postman from <https://www.postman.com/downloads/>, MySQL Shell from your package
manager or <https://dev.mysql.com/downloads/shell/>.

Check MySQL Shell (open a new terminal so the PATH is updated):

```bash
mysqlsh --version      # mysqlsh   Ver 8.4.x ...
```

You can also run Postman collections from the terminal with **Newman**, Postman's command-line
runner. It needs only Node.js: `npx newman ...` downloads it on first use.

> No MySQL client installed? The database checks below fall back to the `mysql` client that
> is already inside the `db` container: `docker compose exec db mysql -ucontacts -pcontacts contactsdb`.

## Step 2: run the Postman collection

The collection is [`postman/Contacts-API.postman_collection.json`](../../postman/Contacts-API.postman_collection.json).

**In the Postman app:** *Import* → choose the file → open the **Contacts API** collection →
*Run* → *Run Contacts API*. Or click one request at a time and press *Send*; the *Test Results*
tab shows its checks.

**From the terminal:**

```bash
npx newman run postman/Contacts-API.postman_collection.json
```

```
→ 03 Create contact (messy input)
  POST http://localhost:4200/api/contacts [201 Created, ...]
  √  status 201 Created
  √  Location header points at the new contact
  √  name is tidied
  √  email is trimmed and lower-cased
  √  phone is normalised
...
│              assertions │               31 │               0 │
```

The eleven requests run in order and tell one story:

| # | Request | What it proves |
|---|---|---|
| 01 | Health check | Spring Boot is UP |
| 02 | List contacts | sorted by last name, then first name |
| 03 | Create (messy input) | `"  mary   jane "` → `Mary Jane`, `" POSTMAN...@EXAMPLE.COM "` → lower case, `(415) 555-0123` → `+14155550123`, 201 + `Location` |
| 04 | Get by id | the contact can be read back |
| 05 | Duplicate email | same email in upper case → **409** `Duplicate email` |
| 06 | Invalid fields | **400** with one message per field |
| 07 | Short phone | 7 digits → **400** `Phone must have between 10 and 15 digits` |
| 08 | Update | international phone keeps its country code: `+442079460958` |
| 09 | Search | `?q=tested` finds the updated contact |
| 10 | Delete | **204** No Content |
| 11 | Get the deleted contact | **404** `Contact not found` |

Two Postman ideas make this work:

- **Variables.** `{{baseUrl}}` is `http://localhost:4200`, so requests go through the Node.js
  server exactly as the browser's do. Change it to `http://localhost:8080` (collection →
  *Variables*, or `newman run ... --env-var baseUrl=http://localhost:8080`) to call Spring Boot
  directly.
- **Scripts.** Request 03 has a *pre-request* script that makes a fresh email
  (`postman.<time>@example.com`) every run, and a *test* script that saves the new id:

  ```js
  const c = pm.response.json();
  pm.collectionVariables.set('contactId', c.id);       // used by requests 04, 08, 10, 11
  pm.test('name is tidied', () => pm.expect(c.fullName).to.eql("Mary Jane O'Brien"));
  ```

Because the collection creates its own contact and deletes it at the end, it never touches
your real contacts.

## Step 3: connect a MySQL client

The `db` service publishes MySQL on host port **3307** (see `docker-compose.yml`), so a local
MySQL on 3306 does not clash.

| Setting | Value |
|---|---|
| Host | `127.0.0.1` |
| Port | `3307` |
| Database | `contactsdb` |
| User / password | `contacts` / `contacts` (the defaults in `docker-compose.yml`) |

```bash
mysqlsh --sql --uri contacts@127.0.0.1:3307/contactsdb
```

```sql
SELECT id, first_name, last_name, email, phone FROM contact ORDER BY last_name, first_name;
SELECT version, description, success FROM flyway_schema_history;
SHOW INDEX FROM contact;     -- PRIMARY and uk_contact_email
\quit
```

MySQL Workbench, DBeaver and the database panel in IntelliJ or VS Code connect with the same
settings. [`database/queries.sql`](../../database/queries.sql) has more queries to explore with:
the table's columns, Flyway's history, what the search box does in SQL, contacts per country
code, and contacts that were edited.

## Step 4: verify the database directly

The API could, in theory, answer correctly while storing something wrong. So we also check
the table itself. [`database/verify.sql`](../../database/verify.sql) is one query where every
row is a check and `violations` counts the rows that break it:

```bash
mysqlsh --sql --uri contacts@127.0.0.1:3307 -f database/verify.sql
```

```
+----------------------------------------------+------------+--------+
| check_name                                   | violations | result |
+----------------------------------------------+------------+--------+
| 01 Flyway ran V1 and V2 successfully         |          0 | PASS   |
| 02 contact table has its 7 columns           |          0 | PASS   |
| 03 unique constraint uk_contact_email exists |          0 | PASS   |
| 04 no duplicate emails (any case)            |          0 | PASS   |
| 05 emails are trimmed and lower-case         |          0 | PASS   |
| 06 phones look like +<10-15 digits>          |          0 | PASS   |
| 07 names are trimmed, single-spaced          |          0 | PASS   |
| 08 names start with a capital letter         |          0 | PASS   |
| 09 no blank required fields                  |          0 | PASS   |
| 10 updated_at is never before created_at     |          0 | PASS   |
+----------------------------------------------+------------+--------+
```

Each check is plain SQL. Two tricks are worth knowing:

```sql
-- 05: the table's collation ignores case, so 'A' = 'a'. BINARY makes it case-sensitive.
SELECT COUNT(*) FROM contact WHERE BINARY email <> BINARY LOWER(TRIM(email));

-- 06: REGEXP checks the stored phone format.
SELECT COUNT(*) FROM contact WHERE phone NOT REGEXP '^[+][0-9]{10,15}$';
```

**Prove the checks can fail.** A check that always says PASS proves nothing. Insert a bad row
inside a transaction, run the checks, then roll it back so nothing is kept:

```sql
START TRANSACTION;
INSERT INTO contact (first_name, last_name, email, phone, created_at, updated_at)
VALUES (' bad  name', 'lower', 'Neg.Test@Example.com', '555-0101', NOW(6), DATE_SUB(NOW(6), INTERVAL 1 DAY));
-- now paste the SELECT from database/verify.sql: checks 05, 06, 07, 08 and 10 show 1 and FAIL
ROLLBACK;
```

## Step 5: the round trip, in one script

[`scripts/verify-db.sh`](../../scripts/verify-db.sh) puts it together. It runs `verify.sql`,
then follows one contact from the API into the table and out again:

1. `POST` `"  ada  "`, `"de la cruz"`, `" DB.Check.<time>@Example.COM "`, `"(512) 555-0142"` through the API.
2. `SELECT` the row straight from MySQL and compare each column with what the business rules
   promise: `Ada`, `De La Cruz`, the lower-case email, `+15125550142`.
3. `INSERT` a second row with the same email **directly in SQL**, skipping the API. MySQL
   itself refuses it with `Duplicate entry ... for key 'contact.uk_contact_email'`: the
   database is the last line of defence, as Chapter 2 promised.
4. `DELETE` through the API, then `SELECT` again: the row is gone.

```bash
./scripts/verify-db.sh
```

```
Client: MySQL Shell (...) on 127.0.0.1:3307
1. Schema and business-rule checks (database/verify.sql)
  ...
  ok    every verify.sql check passes
  ok    verify.sql ran all 10 checks
2. Round trip: API write, database read
  ok    API created the contact
  ok    row is in MySQL
  ok    first_name stored tidied
  ok    last_name stored tidied
  ok    email stored lower-case
  ok    phone stored as +digits
  ok    created_at and updated_at set
  ok    MySQL itself blocks a duplicate email
  ok    API delete -> 204
  ok    row is gone from MySQL

12 passed, 0 failed
```

The script uses MySQL Shell when it finds it, and the `mysql` client inside the `db` container
when it does not. That is why CI can run it too: Chapter 9's `e2e` job runs the Postman
collection and this script after the smoke test.

## The full test suite

| Layer | Command | Count |
|---|---|---|
| Code: JUnit 5 | `cd backend && ./mvnw test` | 24 tests |
| Code: Vitest | `cd frontend && npx ng test --watch=false` | 4 tests |
| Running app: smoke test | `./scripts/smoke-test.sh` | 14 checks |
| Running app: Postman | `npx newman run postman/Contacts-API.postman_collection.json` | 11 requests, 31 assertions |
| Running app: database | `./scripts/verify-db.sh` | 12 checks: the 10 SQL rules + an API-to-database round trip |

Next: [Chapter 11, Debugging in Docker with VS Code](11-debugging-in-docker.md).

Back to the [tutorial index](README.md) or the [main README](../../README.md).
