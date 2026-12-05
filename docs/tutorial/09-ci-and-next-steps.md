# 9. CI and next steps

## Continuous integration with GitHub Actions

A test suite only helps if it runs. GitHub Actions runs ours on **every push and pull
request**, on a fresh Linux machine, so "works on my machine" problems show up immediately.

### `.github/workflows/ci.yml`

```yaml
name: CI
on:
  push:
    branches: [main]
  pull_request:
  workflow_dispatch:

jobs:
  backend:                                   # JUnit, with H2: no Docker needed
    runs-on: ubuntu-latest
    defaults: { run: { working-directory: backend } }
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with: { distribution: temurin, java-version: '17', cache: maven }
      - run: ./mvnw -B test

  frontend:                                  # Vitest + production build
    runs-on: ubuntu-latest
    defaults: { run: { working-directory: frontend } }
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-node@v7
        with: { node-version: '24', cache: npm, cache-dependency-path: frontend/package-lock.json }
      - run: npm ci
      - run: npx ng test --watch=false
      - run: npm run build

  e2e:                                       # the real one-step start
    runs-on: ubuntu-latest
    needs: [backend, frontend]               # only if both passed
    steps:
      - uses: actions/checkout@v7
      - run: docker compose up --build --detach --wait
      - run: ./scripts/smoke-test.sh
      - run: npx --yes newman run postman/Contacts-API.postman_collection.json
      - run: ./scripts/verify-db.sh
      - if: failure()
        run: docker compose logs --no-color
      - if: always()
        run: docker compose down -v
```

```
push ──▶ backend (JUnit) ──┐
     └─▶ frontend (Vitest) ┴──▶ e2e (docker compose up + smoke, Postman, SQL checks)
```

The first two jobs run **in parallel**. The `e2e` job runs only if both pass, and uses the
exact command a learner uses: if it is green, the one-step start works on a clean machine.
See the results in the repository's **Actions** tab.

## What you built

| Concept | Where you met it |
|---|---|
| Layered architecture (controller, service, repository) | Chapter 3 |
| DTOs vs entities | Chapter 3 |
| Versioned schema migrations (Flyway) | Chapters 2, 3 |
| Configuration through environment variables | Chapters 3, 7, 8 |
| Validation at two levels, business rules in one place | Chapters 4, 6 |
| Consistent error format (RFC 9457) | Chapter 4 |
| Unit, slice and context tests; mocks; parameterised tests | Chapter 5 |
| Signals, reactive forms, `HttpClient` | Chapter 6 |
| Reverse proxy, same-origin API, cache headers | Chapter 7 |
| Multi-stage images, health checks, start-up order | Chapter 8 |
| CI pipeline | Chapter 9 |

## Ideas to extend it yourself

Each one touches every tier, which makes it good practice:

1. **Add a field** (`company`): write `V3__add_company.sql`, add it to the entity, request,
   response, form and list. Never edit V1.
2. **Paging**: return `Page<ContactResponse>` with `Pageable` in the controller; add
   *Previous* / *Next* in the UI.
3. **Sort options**: `?sort=email,desc`.
4. **Integration tests on real MySQL** with Testcontainers, next to the H2 tests.
5. **API documentation** with springdoc-openapi (Swagger UI at `/swagger-ui.html`).
6. **Security**: Spring Security with a login, then send the token from Angular with an
   `HttpInterceptor`.
7. **Routing**: a separate `/contacts/:id` detail page with the Angular router.
8. **Deploy**: push the two images to a registry and run the same compose file on a server.

Next: [Chapter 10, Postman and a MySQL client](10-postman-and-mysql.md).

Back to the [tutorial index](README.md) or the [main README](../../README.md).
