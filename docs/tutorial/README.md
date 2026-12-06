# Tutorial: build a full stack Java app, end to end

This tutorial rebuilds the Contacts app in this repository **from an empty folder**, one tier
at a time. Each chapter ends with something you can run and check, so you always know you are
on track.

```
   Chapter 6-7                  Chapter 3-5                     Chapter 2
┌──────────────────┐  /api  ┌──────────────────────┐  JDBC  ┌──────────────┐
│ Angular + Node.js│──────▶│ Spring Boot REST API │──────▶│ MySQL        │
└──────────────────┘        └──────────────────────┘        └──────────────┘
                 Chapter 8: Docker Compose starts all three with one command
```

| # | Chapter | You will end with |
|---|---|---|
| 1 | [Set up your tools](01-setup.md) | Java, Node.js, Docker installed and checked |
| 2 | [The database: MySQL in Docker](02-database.md) | a MySQL server you can connect to |
| 3 | [The REST API with Spring Boot](03-spring-boot-api.md) | `curl` creating and listing contacts |
| 4 | [Business rules and error handling](04-business-logic.md) | clean data and clear 400/404/409 errors |
| 5 | [Testing with JUnit 5](05-testing.md) | 24 passing tests |
| 6 | [The Angular UI](06-angular-ui.md) | a working screen at localhost:4200 |
| 7 | [The Node.js server](07-node-server.md) | the production UI server with an API proxy |
| 8 | [Docker: one-step start](08-docker.md) | `docker compose up` runs everything |
| 9 | [CI and next steps](09-ci-and-next-steps.md) | GitHub Actions checking every push |
| 10 | [Postman and a MySQL client](10-postman-and-mysql.md) | API tests in Postman and SQL checks on the real database |
| 11 | [Debugging in Docker with VS Code](11-debugging-in-docker.md) | one Save followed through all four tiers with breakpoints |

**Time:** about 3 to 4 hours if you type everything; 30 minutes if you read along with the
finished code open.

**How to read the code blocks.** A heading such as
`backend/src/main/java/com/example/contacts/contact/Contact.java` means "create this file with
this content". Long files that are pure styling (CSS) are linked instead of printed.

**Stuck?** Every file in this tutorial exists in this repository. Compare yours with it.

**Just want to see it run first?** Go back to the [main README](../../README.md) and run
`./start.sh` (or `.\start.ps1` on Windows).
