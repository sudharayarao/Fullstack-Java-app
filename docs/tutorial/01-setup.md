# 1. Set up your tools

You need four things. Install them, then check each one from a terminal.

| Tool | Why | Get it | Check |
|---|---|---|---|
| **Java 17 or newer (JDK)** | compiles and runs Spring Boot | [Adoptium Temurin](https://adoptium.net/) | `java -version` |
| **Node.js 20 or newer** (24 recommended) | builds Angular, runs the UI server | [nodejs.org](https://nodejs.org/) | `node --version` |
| **Docker Desktop** (Docker Engine on Linux) | runs MySQL and, later, the whole app | [docker.com](https://www.docker.com/products/docker-desktop/) | `docker version` |
| **Git** | gets the code, tracks your changes | [git-scm.com](https://git-scm.com/) | `git --version` |

You do **not** need to install Maven (the project brings the Maven Wrapper, `mvnw`), MySQL
(it runs in Docker) or the Angular CLI (we run it through `npx`).

## Windows notes

- Docker Desktop on Windows needs **WSL 2**. The installer turns it on and asks you to
  **restart**. After the restart, open Docker Desktop once and wait for *Engine running*.
- Use **PowerShell** or **Git Bash**. Commands in this tutorial are written for Git Bash /
  macOS / Linux; where PowerShell differs, both are shown. On Windows, `./mvnw` is `.\mvnw`.

## Check that Docker really works

```bash
docker run --rm hello-world
```

You should see `Hello from Docker!`. If you see *cannot connect to the Docker daemon*, Docker
Desktop is not running yet.

## Make the project folder

```bash
mkdir Fullstack-Java-app
cd Fullstack-Java-app
git init
```

Everything in the next chapters goes inside this folder:

```
Fullstack-Java-app/
├── backend/     Chapter 3-5
├── frontend/    Chapter 6-7
└── docker-compose.yml   Chapter 2 and 8
```

## A 60-second picture of the stack

- **MySQL** stores rows in a table. It knows nothing about HTTP.
- **Spring Boot** is a Java program that listens for HTTP requests (`GET /api/contacts`),
  checks them, applies business rules, and talks SQL to MySQL.
- **Angular** is a TypeScript app that runs **in the browser**. It draws the screen and calls
  the REST API with `HttpClient`.
- **Node.js** runs a tiny web server that hands the browser the Angular files and forwards
  `/api` calls to Spring Boot.
- **Docker** packs each tier into a container image; **Docker Compose** starts them together,
  in the right order.

Next: [2. The database](02-database.md)
