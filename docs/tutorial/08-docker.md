# 8. Docker: one-step start

Right now, running the app means: start MySQL, start Spring Boot, build Angular, start Node,
in that order, in three terminals, with the right Java and Node versions installed. Docker
turns each tier into an **image** (a sealed package with everything it needs) and Docker
Compose starts all of them with one command.

| Word | Meaning |
|---|---|
| **image** | a read-only package: OS files + runtime + your app. Built from a `Dockerfile` |
| **container** | a running instance of an image |
| **multi-stage build** | one stage compiles (big, with compilers), the last stage only runs (small) |
| **Compose service** | one container definition in `docker-compose.yml` |
| **health check** | a command Docker runs to decide if a container is *healthy* |

## Step 1: the API image

### `backend/Dockerfile`

```dockerfile
# ---- Stage 1: build the jar with the Maven wrapper ----
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# Build files first, then download dependencies. Docker caches this layer,
# so later builds skip the download unless pom.xml changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Now the source. Tests run in CI and with ./mvnw test, so skip them here.
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/contacts-api-*.jar app.jar

# ---- Stage 2: the runtime image (no compiler, no Maven, no source) ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
USER app
COPY --from=build /workspace/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

### `backend/.dockerignore`

```
target/
.idea/
.vscode/
*.iml
```

Why each choice:

- **Two stages**: the JDK + Maven + downloaded libraries are hundreds of MB. The final image
  is a small Alpine Linux with only a Java *runtime* and one jar.
- **Copy `pom.xml` before `src/`**: Docker caches each step. Changing a `.java` file reuses
  the slow "download dependencies" layer.
- **`USER app`**: never run your app as root inside a container.
- **`.dockerignore`**: keeps your local `target/` folder out of the build.

## Step 2: the UI image

### `frontend/Dockerfile`

```dockerfile
# ---- Stage 1: compile Angular into plain HTML/CSS/JS ----
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# ---- Stage 2: the Node.js server plus the compiled files ----
FROM node:24-alpine
ENV NODE_ENV=production
WORKDIR /app
COPY server/package.json server/package-lock.json ./
RUN npm ci --omit=dev
COPY server/server.js ./
COPY --from=build /app/dist/frontend/browser ./public
USER node
EXPOSE 4200
CMD ["node", "server.js"]
```

### `frontend/.dockerignore`

```
node_modules/
server/node_modules/
dist/
.angular/
.vscode/
```

The final image holds Node, Express and the compiled files. The Angular compiler, TypeScript
and all of `node_modules` from stage 1 are left behind. `server.js` finds the files in
`./public` (Chapter 7's `STATIC_DIR` logic).

## Step 3: the full `docker-compose.yml`

Add two services under the `db` service from Chapter 2:

```yaml
  api:
    build: ./backend
    environment:
      DB_URL: jdbc:mysql://db:3306/contactsdb      # "db" = the service name
      DB_USERNAME: contacts
      DB_PASSWORD: ${DB_PASSWORD:-contacts}
    ports:
      - "8080:8080"
    depends_on:
      db:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://localhost:8080/actuator/health | grep -q UP"]
      interval: 5s
      timeout: 5s
      retries: 30
      start_period: 20s

  ui:
    build: ./frontend
    environment:
      PORT: 4200
      API_URL: http://api:8080                       # "api" = the service name
    ports:
      - "4200:4200"
    depends_on:
      api:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "wget -qO- http://localhost:4200/healthz | grep -q UP"]
      interval: 5s
      timeout: 3s
      retries: 10
```

Two ideas make this work:

**1. Service names are host names.** Compose puts all three containers on one private
network. Inside it, the API reaches MySQL at `db:3306` and Node reaches the API at
`api:8080`. That is why we made `DB_URL` and `API_URL` configurable: no code changes, only
environment variables.

```
your machine                         Docker network "contacts_default"
localhost:4200 ─────────▶ ui  ──── http://api:8080 ────▶ api ──── db:3306 ────▶ db
localhost:8080 ─────────────────────────────────────────▶ api
localhost:3307 ──────────────────────────────────────────────────────────────▶ db
```

**2. Start-up order with health checks.** `depends_on` alone only waits for a container to
*start*, but MySQL takes several seconds to accept connections, and Spring Boot would crash
trying to run Flyway. `condition: service_healthy` waits for the health check:

```
db starts ─▶ mysqladmin ping OK ─▶ db healthy
                                    └─▶ api starts ─▶ /actuator/health UP ─▶ api healthy
                                                                              └─▶ ui starts ─▶ healthy
```

## Step 4: one-step start scripts

`docker compose up --build --detach --wait` builds, starts in the background, and **waits
until every health check passes**. The scripts add a Docker check and print the URLs:

### `start.sh` (macOS, Linux, Git Bash)

```sh
#!/usr/bin/env sh
set -e
cd "$(dirname "$0")"
if ! docker info >/dev/null 2>&1; then
  echo "Docker is not running. Start Docker Desktop and try again."; exit 1
fi
docker compose up --build --detach --wait
echo "App: http://localhost:4200   API: http://localhost:8080/api/contacts"
```

`start.ps1` does the same for Windows PowerShell; `stop.sh` / `stop.ps1` run
`docker compose down`. Make the shell scripts executable once: `chmod +x start.sh stop.sh`.

## Step 5: run it

Stop anything from earlier chapters that uses ports 4200, 8080 or 3307 (`Ctrl+C` in those
terminals, and `docker compose down`). Then:

```bash
./start.sh                  # Windows: .\start.ps1
```

```
 ✔ Container contacts-db-1   Healthy
 ✔ Container contacts-api-1  Healthy
 ✔ Container contacts-ui-1   Healthy
App: http://localhost:4200   API: http://localhost:8080/api/contacts
```

The first run takes a few minutes (base images and libraries download). Later runs reuse
the cache and take seconds.

## Step 6: prove it works end to end

`scripts/smoke-test.sh` drives the running stack through the Node server, exactly like the
browser: create with messy input, check the clean-up, duplicate email, invalid input, update,
search, delete, 404.

```bash
./scripts/smoke-test.sh
```

```
  ok    UI page loads
  ok    create returns an id
  ok    name is tidied
  ok    duplicate email -> 409
  ...
14 passed, 0 failed
```

## Everyday commands

| Command | What it does |
|---|---|
| `docker compose ps` | status and health of the three containers |
| `docker compose logs -f api` | follow the Spring Boot log |
| `docker compose exec db mysql -ucontacts -pcontacts contactsdb` | SQL prompt in MySQL |
| `docker compose up --build -d api` | rebuild and restart only the API after a code change |
| `docker compose down` | stop and remove containers (data kept in the volume) |
| `docker compose down -v` | also delete the database volume: fresh start, seed data again |

Next: [9. CI and next steps](09-ci-and-next-steps.md)
