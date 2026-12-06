# 11. Debugging the whole app in Docker with VS Code

Logs tell you *that* something happened. A debugger lets you stop the app in the middle of a
request and look around: which values arrived, which branch ran, what is about to be saved.
This chapter debugs all four tiers **while they run in Docker**, and follows one click on
*Save* from the browser all the way into MySQL.

```
 Chrome            Node.js :4200          Spring Boot :8080            MySQL :3307
 ───────           ─────────────          ─────────────────            ───────────
 breakpoint in  ─▶ breakpoint in      ─▶  breakpoint in            ─▶ SQL in the logs,
 contact.service.ts  the /api proxy        ContactService.create       row in the table
 (source maps)     (inspector :9229)      (JDWP :5005)
```

## How it works: a debug override file

[`docker-compose.debug.yml`](../../docker-compose.debug.yml) is merged **on top of**
`docker-compose.yml`. It changes only what debugging needs, so debug mode runs the same
containers as normal mode:

| Tier | What debug mode changes | Port |
|---|---|---|
| Angular | builds with `--configuration=development`: readable code plus **source maps** | 4200 (same) |
| Node.js | starts with `node --inspect=0.0.0.0:9229 server.js` | 9229 |
| Spring Boot | `JAVA_TOOL_OPTIONS=-agentlib:jdwp=...address=*:5005`: the Java debugger listens | 5005 |
| Spring Boot | logs each SQL statement and its values (`org.hibernate.SQL`, `org.hibernate.orm.jdbc.bind`) | - |
| MySQL | the **general query log**: every statement MySQL receives | - |

Three details worth knowing:

- **Debug ports listen on `127.0.0.1` only** (`"127.0.0.1:5005:5005"`), so other computers on
  your network cannot attach. Never use debug mode on a server.
- **`suspend=n`** tells Java to start at once, without waiting for a debugger. Attach whenever
  you like.
- The Angular build is chosen with a Dockerfile **build argument**:
  `ARG BUILD_CONFIGURATION=production` in `frontend/Dockerfile`, which debug mode sets to
  `development`. Normal mode is untouched.

## Step 1: install the VS Code extensions

VS Code debugs Node.js and Chrome out of the box. For Java, install the **Extension Pack for
Java** (VS Code suggests it when you open the folder, from `.vscode/extensions.json`):

```bash
code --install-extension vscjava.vscode-java-pack
```

Open the **repository folder** (`Fullstack-Java-app`) in VS Code, and wait until the status bar
says the Java projects are imported (it finds `backend/pom.xml` by itself).

## Step 2: start in debug mode

Either run the script:

```bash
./start-debug.sh          # Windows: .\start-debug.ps1
```

or let VS Code do it: **Run and Debug** (Ctrl+Shift+D) → choose **Debug all tiers (Docker)** →
press **F5**. Its `preLaunchTask` runs the same `docker compose -f docker-compose.yml -f
docker-compose.debug.yml up --build --detach --wait`, then attaches to all three:

| Launch configuration (`.vscode/launch.json`) | Attaches to |
|---|---|
| Attach: Spring Boot (Docker :5005) | the JVM in the `api` container |
| Attach: Node.js server (Docker :9229) | the Node process in the `ui` container; `remoteRoot: /app` maps it to `frontend/server` |
| Browser: Angular UI (Chrome) | a new Chrome window on <http://localhost:4200>; `webRoot` maps the source maps to `frontend/src` |

The Call Stack panel now lists three debug sessions.

## Step 3: follow one Save, tier by tier

Set these four breakpoints (click left of the line number; a red dot appears):

| # | File | Line | Stops when |
|---|---|---|---|
| 1 | `frontend/src/app/contact.service.ts` | the `create(...)` method's `return this.http.post(...)` | the browser is about to send the POST |
| 2 | `frontend/server/node_modules/http-proxy-middleware/dist/http-proxy-middleware.js` | 58, `await this.proxy.web(req, res, ...)` | Node forwards `/api/...` to Spring Boot |
| 3 | `backend/src/main/java/com/example/contacts/contact/ContactController.java` | the `create` method's first line | the request reaches Spring Boot |
| 4 | `backend/src/main/java/com/example/contacts/contact/ContactService.java` | 58, `Contact contact = new Contact(` | the business rules have checked the email |

> Breakpoint 2 is in a library file because `server.js` itself has no code that runs for an
> API call: one line hands `/api` to the proxy library. To open it, run `npm install` once in
> `frontend/server` (it is the same version as in the container). Want to see `server.js`
> stop? Put a breakpoint on line 61 and reload the page: that is the page request.

Now, in the Chrome window VS Code opened, add a contact with untidy input, for example
first name `  mary   jane `, email `Mary@Example.COM`, phone `(415) 555-0123`, and press
**Save**. Then:

1. **Chrome stops in `contact.service.ts`.** Hover over `contact` to see exactly what the form
   sends: still untidy (extra spaces, capital letters), because the rules live on the server. Press **F5** (Continue).
2. **Node stops in the proxy.** In the Variables panel, open `req`: `method` is `POST`,
   `originalUrl` is `/api/contacts`. This is the moment the Node tier hands the request to
   `http://api:8080`. Continue.
3. **Java stops in `ContactController.create`.** Hover over `request`: Spring has already
   turned the JSON into a `ContactRequest`. Its constructor trims each field, so the first name
   is now `mary   jane`: the ends are trimmed, the double space inside is not yet. Validation has passed (an invalid request
   never reaches this line; it becomes a 400 first). Continue.
4. **Java stops in `ContactService.create` at line 58.** `email` is already
   `mary@example.com`. Press **F10** (Step Over) a few times and watch the `Contact` being
   built with the tidied name and the `+14155550123` phone. Press **F11** (Step Into) on
   `normalizePhone` to walk through the phone rule line by line. Continue.
5. **See the SQL.** Run the VS Code task *Show SQL from Hibernate (api log)*
   (Terminal → Run Task), or `docker compose logs -f api`:

   ```
   insert into contact (created_at,email,first_name,last_name,phone,updated_at) values (?,?,?,?,?,?)
   binding parameter (2:VARCHAR) <- [mary@example.com]
   binding parameter (3:VARCHAR) <- [Mary Jane]
   binding parameter (5:VARCHAR) <- [+14155550123]
   ```

   And what MySQL itself received, with the values filled in (task *Show SQL MySQL received*):

   ```bash
   docker compose exec db sh -c "tail -f /tmp/mysql-general.log"
   ```

   ```
   Query   insert into contact (created_at,email,first_name,last_name,phone,updated_at)
           values ('2026-12-06 02:10:43.574337','mary@example.com','Mary Jane','...','+14155550123', ...)
   ```

   (Every 5 seconds you also see the health check's `Connect` and `Quit`: that is Docker
   asking "is MySQL alive?".)
6. **See the row.** With MySQL Shell from [Chapter 10](10-postman-and-mysql.md):

   ```sql
   SELECT * FROM contact WHERE email = 'mary@example.com';
   ```

## Useful moves while paused

| Key / panel | What it does |
|---|---|
| F5 | Continue to the next breakpoint |
| F10 / F11 / Shift+F11 | Step over / into / out of a method |
| Variables, Watch | every local variable; add expressions to Watch, such as `request.email().trim()` |
| Debug Console | run code in the paused frame: `normalizeName("  ada  lovelace ")` in Java, `req.headers` in Node |
| Right-click a breakpoint → Edit Condition | stop only when it matters, such as `request.email().contains("test")` |
| Right-click the gutter → Add Logpoint | print a message without stopping, such as `email = {email}` |
| Call Stack | how you got here: `ContactController.create` → Spring's transaction proxy → `ContactService.create` |

**Debugging an error.** Try to save a contact whose email already exists. With a breakpoint
at the `throw new DuplicateEmailException(email)` line in `ContactService`, you stop just
before the exception; Continue, and `GlobalExceptionHandler` turns it into the 409 that the
form shows under the email field.

## Good to know

- **A paused request is really paused.** The browser waits, and Docker's health check may
  mark the container *unhealthy* while you are stopped. It recovers when you continue.
- **Changed some code?** The containers run what was built into the images. Run
  `./start-debug.sh` again to rebuild, then re-attach (the Node configuration re-attaches by
  itself, thanks to `"restart": true`). For instant reloads while you edit, run the tiers
  outside Docker as in the README's *Develop without rebuilding images*.
- **Breakpoint shows as a grey hollow circle?** VS Code could not match it to running code.
  For Java, check the folder you opened is the repository root and the Java projects are
  imported. For Angular, check you are in debug mode: the normal build has no source maps.
- **Back to normal mode:** `./start.sh` rebuilds the production images and closes the debug
  ports. `./stop.sh` stops everything.

## Without VS Code

The same ports work with other tools: IntelliJ IDEA (*Run → Edit Configurations → Remote JVM
Debug*, port 5005), Chrome's own DevTools for Node (`chrome://inspect` → *Configure* →
`localhost:9229`), and the browser's DevTools for Angular (*Sources* tab, `src/app/...`).
Even the JDK's command-line debugger can attach:

```bash
jdb -connect com.sun.jdi.SocketAttach:hostname=localhost,port=5005
> stop at com.example.contacts.contact.ContactService:58
```

Back to the [tutorial index](README.md) or the [main README](../../README.md).
