# 2. The database: MySQL in Docker

Instead of installing MySQL, we run it as a container. Create the first version of
`docker-compose.yml` with just the database.

### `docker-compose.yml`

```yaml
name: contacts

services:
  db:
    image: mysql:8.4
    environment:
      MYSQL_DATABASE: contactsdb        # created on first start
      MYSQL_USER: contacts              # the app's own account (not root)
      MYSQL_PASSWORD: ${DB_PASSWORD:-contacts}
      MYSQL_ROOT_PASSWORD: ${DB_ROOT_PASSWORD:-rootpass}
    ports:
      - "3307:3306"                     # host 3307, so a local MySQL on 3306 does not clash
    volumes:
      - db-data:/var/lib/mysql          # data survives "docker compose down"
    healthcheck:
      test: ["CMD-SHELL", "mysqladmin ping -h 127.0.0.1 -u root -p$${MYSQL_ROOT_PASSWORD} --silent"]
      interval: 5s
      timeout: 5s
      retries: 30
      start_period: 20s

volumes:
  db-data:
```

What each part means:

| Line | Meaning |
|---|---|
| `image: mysql:8.4` | use the official MySQL 8.4 (long-term support) image |
| `environment` | the image reads these on first start: it creates database `contactsdb` and user `contacts` |
| `${DB_PASSWORD:-contacts}` | use the `DB_PASSWORD` environment variable if set, otherwise `contacts` |
| `ports: "3307:3306"` | *host port : container port*. Your machine reaches MySQL at `localhost:3307` |
| `volumes` | the data files live in a named Docker volume, not inside the container, so they survive restarts |
| `healthcheck` | Docker pings MySQL every 5 s; the container becomes **healthy** when MySQL answers. Chapter 8 uses this to start the API only after the DB is ready |
| `$$` | Compose would expand `$VAR` itself; `$$` passes a literal `$` to the container's shell |

## Start it and look inside

```bash
docker compose up -d db          # -d = detached (in the background)
docker compose ps                # wait for STATUS "healthy"
docker compose exec db mysql -ucontacts -pcontacts contactsdb -e "SELECT VERSION();"
```

You should see a version number like `8.4.x`. The database exists but is **empty**: we did
not create any table. That is on purpose.

## Who creates the table? Flyway

We will not type `CREATE TABLE` into a MySQL prompt. Instead, the schema lives **in the code**,
as numbered SQL files, and a library called **Flyway** applies them when the API starts:

```
backend/src/main/resources/db/migration/
├── V1__create_contact_table.sql     runs once, first
└── V2__seed_sample_contacts.sql     runs once, second
```

Flyway records each file it ran in a table called `flyway_schema_history`. Next start, it
sees V1 and V2 are done and skips them. When you need a new column later, you add
`V3__add_company.sql`; you never edit V1. Every developer, test run and server ends up with
the same schema. You will create these files in the next chapter.

## The table we are about to make

```
contact
┌────────────┬──────────────┬──────────────────────────────────────┐
│ id         │ BIGINT       │ primary key, AUTO_INCREMENT          │
│ first_name │ VARCHAR(50)  │ NOT NULL                             │
│ last_name  │ VARCHAR(50)  │ NOT NULL                             │
│ email      │ VARCHAR(120) │ NOT NULL, UNIQUE                     │
│ phone      │ VARCHAR(16)  │ NOT NULL  (E.164: + and up to 15 digits) │
│ created_at │ DATETIME(6)  │ NOT NULL                             │
│ updated_at │ DATETIME(6)  │ NOT NULL                             │
└────────────┴──────────────┴──────────────────────────────────────┘
```

Leave the database running and continue.

Next: [3. The REST API with Spring Boot](03-spring-boot-api.md)
