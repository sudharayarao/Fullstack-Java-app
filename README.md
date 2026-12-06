# Full Stack Java App: Contacts

A small, complete, hands-on full stack application you can run with **one command** and
rebuild yourself, step by step, with the [tutorial](docs/tutorial/README.md).

| Tier | Technology | Runs on |
|---|---|---|
| **UI** | Angular 22 app, served by a Node.js 24 + Express server | http://localhost:4200 |
| **Middle tier** | Java 17, Spring Boot 4.2 REST API | http://localhost:8080 |
| **Backend** | MySQL 8.4, schema managed by Flyway | localhost:3307 |
| **Packaging** | Docker + Docker Compose | one command |

![The Contacts app: add/edit form on the left, searchable contact list on the right](docs/images/contacts-app.jpg)

It is a minimal contact manager: **add, edit, delete, list and search** contacts. Each contact
has a **first name, last name, email and phone**.

---

## Run it in one step

You need only **[Docker Desktop](https://www.docker.com/products/docker-desktop/)** (Windows/macOS)
or Docker Engine (Linux), running.

```bash
git clone https://github.com/sudharayarao/Fullstack-Java-app.git
cd Fullstack-Java-app
```

| Windows (PowerShell) | macOS / Linux / Git Bash | Any OS, plain Docker |
|---|---|---|
| `.\start.ps1` | `./start.sh` | `docker compose up --build` |

The first run downloads base images and libraries (a few minutes). Then it starts,
**in order**: MySQL → Spring Boot → Node.js, each waiting until the previous one is healthy.
Open **http://localhost:4200**.

Stop with `.\stop.ps1` / `./stop.sh` (or `docker compose down`). Add `-v` to also delete the database.

> If PowerShell refuses to run the script, run it once with
> `powershell -ExecutionPolicy Bypass -File .\start.ps1`.

---

## How it fits together

[![Architecture: the browser runs the Angular app, which calls /api on the Node.js UI server (:4200). Node proxies /api to the Spring Boot container (:8080), where ContactController calls ContactService, which uses ContactRepository to run SQL against MySQL 8.4 in its own container. Flyway migrates MySQL at start-up, and GlobalExceptionHandler turns exceptions into Problem Details errors.](docs/images/architecture.png)](https://sudharayarao.dev/architecture/diagrams/fullstack-java-app/contacts-app.html)

*Click the diagram to open the interactive version.*

1. The browser loads the Angular app from the **Node.js server**.
2. Angular calls `/api/contacts`. The Node server **forwards** (proxies) that call to Spring Boot,
   so the browser only ever talks to one address (no CORS setup needed).
3. Spring Boot validates the request, applies the **business rules**, and reads/writes **MySQL**
   through Spring Data JPA.
4. On start-up, **Flyway** creates the table and adds three sample contacts.

## REST API

| Method | URL | What it does | Success | Errors |
|---|---|---|---|---|
| GET | `/api/contacts` | list, sorted by last name | 200 | |
| GET | `/api/contacts?q=ada` | search first name, last name, email | 200 | |
| GET | `/api/contacts/{id}` | one contact | 200 | 404 |
| POST | `/api/contacts` | create | 201 + `Location` | 400, 409 |
| PUT | `/api/contacts/{id}` | update | 200 | 400, 404, 409 |
| DELETE | `/api/contacts/{id}` | delete | 204 | 404 |

Try it:

```bash
curl http://localhost:8080/api/contacts
curl -X POST http://localhost:8080/api/contacts -H "Content-Type: application/json" \
     -d '{"firstName":"katherine","lastName":"johnson","email":"Katherine@NASA.gov","phone":"(757) 555-0100"}'
```

Errors always come back in one shape ([RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457)):

```json
{ "status": 409, "title": "Duplicate email",
  "detail": "A contact with email katherine@nasa.gov already exists",
  "errors": { "email": "A contact with email katherine@nasa.gov already exists" } }
```

## Business rules

All of them live in [`ContactService.java`](backend/src/main/java/com/example/contacts/contact/ContactService.java)
and are covered by JUnit tests.

| Rule | Example |
|---|---|
| Names are tidied: trimmed, spaces collapsed, each part capitalised | `"  mary   jane "` → `Mary Jane`, `o'brien-smith` → `O'Brien-Smith` |
| Emails are stored in lower case and must be **unique** (case-insensitive) | `Ada@Example.COM` is the same as `ada@example.com` → **409 Conflict** |
| Phone numbers are stored in one format (E.164) | `(415) 555-0101` → `+14155550101`, `+44 20 7946 0958` → `+442079460958` |
| A phone number must have 10 to 15 digits | `555-0101` → **400 Bad Request** |
| Required fields and length limits are checked before any business logic runs | empty first name → **400** with a message per field |

## Tests

| What | Command | Count |
|---|---|---|
| Backend JUnit 5 (unit, web slice, JPA slice, full context) | `cd backend && ./mvnw test` | 24 |
| Frontend unit tests (Vitest) | `cd frontend && npx ng test --watch=false` | 4 |
| End-to-end smoke test on the running stack | `./scripts/smoke-test.sh` | 14 checks |
| Postman API tests (also runs in the Postman app) | `npx newman run postman/Contacts-API.postman_collection.json` | 11 requests, 31 assertions |
| Database checked directly with SQL | `./scripts/verify-db.sh` | 12 checks: the 10 SQL rules + an API-to-database round trip |

The last three need the app running (`./start.sh`). Tutorial
[chapter 10](docs/tutorial/10-postman-and-mysql.md) shows how to set up Postman and a MySQL
client and read the database yourself.

GitHub Actions runs all of them on every push ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)),
including a real `docker compose up`.

## Debug it in Docker with VS Code

Debug all four tiers while they run in Docker: breakpoints in the Angular TypeScript (Chrome),
the Node.js server, and the Spring Boot controller and service, plus every SQL statement in
the logs.

```bash
./start-debug.sh        # Windows: .\start-debug.ps1
```

Then in VS Code: **Run and Debug** → **Debug all tiers (Docker)** → F5 (this also starts debug
mode for you). Debug ports listen on localhost only: Java 5005, Node.js 9229. `./start.sh`
returns to the normal build. Walkthrough: [tutorial chapter 11](docs/tutorial/11-debugging-in-docker.md).

## Develop without rebuilding images

Run only MySQL in Docker and the other two tiers on your machine, with live reload:

```bash
docker compose up -d db                        # MySQL on localhost:3307
cd backend  && ./mvnw spring-boot:run          # API on :8080  (Java 17+)
cd frontend && npm install && npm start        # UI on :4200, proxies /api to :8080 (Node 20+)
```

## Project layout

```
Fullstack-Java-app/
├── docker-compose.yml          the three services and their start-up order
├── docker-compose.debug.yml    debug mode: debugger ports, source maps, SQL logs
├── start.ps1 / start.sh        one-step start (stop.ps1 / stop.sh to stop)
├── start-debug.ps1 / .sh       the same, in debug mode (docker-compose.debug.yml)
├── .vscode/                    launch.json + tasks.json: attach VS Code to all tiers in Docker
├── scripts/smoke-test.sh       end-to-end check against the running app
├── scripts/verify-db.sh        checks MySQL directly: SQL rule checks + API/database round trip
├── postman/                    Postman collection: 11 requests with tests (Newman runs it too)
├── database/verify.sql         10 schema and business-rule checks, PASS/FAIL per row
├── database/queries.sql        handy queries for exploring the database
├── backend/                    Spring Boot REST API (middle tier)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/example/contacts/
│       │   ├── contact/        Contact (entity), ContactRepository, ContactService,
│       │   │                   ContactController, ContactRequest/Response (DTOs)
│       │   └── error/          exceptions + GlobalExceptionHandler
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/migration/   V1 create table, V2 sample data (Flyway)
│       └── test/               JUnit tests
├── frontend/                   Angular app (UI tier)
│   ├── Dockerfile
│   ├── proxy.conf.json         dev-time /api proxy for ng serve
│   ├── src/app/                app.ts/html/css, contact.service.ts, contact.ts
│   └── server/server.js        Node.js + Express server used in Docker
└── docs/tutorial/              step-by-step guide to build all of this yourself
```

## Troubleshooting

| Problem | Fix |
|---|---|
| `port is already allocated` | Something else uses 4200, 8080 or 3307. Stop it, or change the left-hand port in `docker-compose.yml`. |
| `Cannot reach the API` in the UI | The API is still starting or crashed: `docker compose logs api`. |
| Want a clean database | `docker compose down -v` then start again. |
| Docker is not running | Start Docker Desktop and wait for "Engine running". |

## Learn more

- **[Tutorial](docs/tutorial/README.md)**: build this app from an empty folder, one tier at a time.
- **Magazine series**: *FULL/STACK*, five illustrated issues that explain every
  feature of this app, one topic per issue, on the
  [magazine shelf](https://sudharayarao.dev/magazine/):
  1. Three Tiers, One Request: architecture, the life of a request, REST design
  2. Data That Lasts: MySQL, Flyway, JPA, repositories, transactions
  3. Rules and Proof: business rules, Problem Details errors, the JUnit test pyramid
  4. Screen and Server: Angular signals and forms, the Node.js server
  5. Ship It in One Step: Dockerfiles, Compose, health checks, CI

Licensed under the Apache License 2.0.
