# 7. The Node.js server

`ng serve` is a **development** server: it recompiles on every save and is not meant for
production. For a real deployment, Angular is compiled once into plain files:

```bash
cd frontend
npm run build
ls dist/frontend/browser
# index.html  main-5PGRWA3E.js  styles-5IUZYK27.css  favicon.ico
```

Those files need a web server, and the `/api` calls still need forwarding to Spring Boot.
That is the job of a small **Node.js + Express** server. It is the "node" in the UI tier.

```
browser ──GET /──────────────▶ Node: index.html
        ──GET /main-xxxx.js──▶ Node: static file from dist/
        ──GET /api/contacts──▶ Node ──proxy──▶ Spring Boot :8080
        ──GET /anything/else─▶ Node: index.html (so the Angular app loads)
```

## Step 1: a separate package for the server

The server has its own tiny `package.json`, so the Docker image ships only what it needs
(Express and a proxy), not the Angular compiler.

```bash
mkdir server && cd server
npm init -y
npm install express http-proxy-middleware
```

Edit `server/package.json` so it uses modern JavaScript modules (`import`) and has a start script:

```json
{
  "name": "contacts-ui-server",
  "private": true,
  "type": "module",
  "main": "server.js",
  "scripts": { "start": "node server.js" },
  "dependencies": { "express": "5.3.0", "http-proxy-middleware": "4.2.2" }
}
```

## Step 2: the server

### `frontend/server/server.js`

```js
import express from 'express';
import { createProxyMiddleware } from 'http-proxy-middleware';
import { existsSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT ?? 4200);
// In Docker this is http://api:8080 ("api" is the service name in docker-compose.yml).
const API_URL = process.env.API_URL ?? 'http://localhost:8080';
// In Docker the build is copied next to server.js; locally it is ../dist/...
const STATIC_DIR =
  process.env.STATIC_DIR ??
  [path.join(here, 'public'), path.join(here, '..', 'dist', 'frontend', 'browser')].find(existsSync);

if (!STATIC_DIR) {
  console.error('Angular build not found. Run "npm run build" in the frontend folder first.');
  process.exit(1);
}

const app = express();
app.disable('x-powered-by');

// Health check used by Docker
app.get('/healthz', (_req, res) => res.json({ status: 'UP' }));

// 1. API calls go to Spring Boot. If Spring Boot is down the client gets a 502.
app.use(createProxyMiddleware({ target: API_URL, changeOrigin: true, pathFilter: '/api' }));

// 2. Static files. Hashed bundles never change, so cache them for a year.
app.use(express.static(STATIC_DIR, {
  index: false,
  setHeaders(res, file) {
    if (/-[A-Z0-9]{8}\.(js|css)$/.test(file)) {
      res.setHeader('Cache-Control', 'public, max-age=31536000, immutable');
    }
  },
}));

// 3. Everything else is the single-page app.
app.use((_req, res) => {
  res.setHeader('Cache-Control', 'no-cache');
  res.sendFile(path.join(STATIC_DIR, 'index.html'));
});

app.listen(PORT, () => console.log(`Contacts UI on http://localhost:${PORT} (API: ${API_URL})`));
```

Points worth understanding:

- **Order matters.** Express tries middleware top to bottom. `/api` must come before the
  catch-all, or API calls would get `index.html`.
- **`pathFilter: '/api'`** instead of `app.use('/api', proxy)`: mounting on a path makes
  Express strip `/api` from the URL, and Spring Boot would receive `/contacts` (404).
- **Configuration by environment variable** (`PORT`, `API_URL`), just like Spring Boot's
  `${DB_URL:...}`. Same code, different place.
- **Cache headers.** `main-5PGRWA3E.js` has a content hash in its name: a new build makes a
  new name, so browsers may cache it forever. `index.html` must never be cached, so users
  always get the latest bundle names.

## Step 3: run the production build locally

Stop `ng serve` if it is running (both use port 4200). With MySQL and the API running:

```bash
cd frontend
npm run build
node server/server.js
```

Open http://localhost:4200: same app, now served the production way. Check the proxy:

```bash
curl http://localhost:4200/api/contacts        # JSON, through Node, from Spring Boot
curl http://localhost:4200/healthz             # {"status":"UP"}
```

Now every tier has run by hand, in three terminals. Chapter 8 replaces that with one command.

Next: [8. Docker: one-step start](08-docker.md)
