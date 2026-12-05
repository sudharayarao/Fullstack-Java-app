// ---------------------------------------------------------------------------
// The UI tier's web server (Node.js + Express).
//
// It does three jobs:
//   1. GET /api/...      -> forwards ("proxies") the call to Spring Boot
//   2. GET /main-*.js    -> serves the built Angular files (dist/frontend/browser)
//   3. any other GET     -> serves index.html, so the Angular app always loads
//
// Because the page and the API come from the same address, the browser never
// makes a cross-origin call, so no CORS setup is needed on Spring Boot.
// ---------------------------------------------------------------------------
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

// Health check used by Docker: is this Node process up?
app.get('/healthz', (_req, res) => res.json({ status: 'UP' }));

// 1. API calls go to Spring Boot. If Spring Boot is down the client gets a 502.
app.use(
  createProxyMiddleware({
    target: API_URL,
    changeOrigin: true,
    pathFilter: '/api',
  }),
);

// 2. Static files. Hashed bundles (main-5PGRWA3E.js) never change, so cache them for a year.
app.use(
  express.static(STATIC_DIR, {
    index: false,
    setHeaders(res, file) {
      if (/-[A-Z0-9]{8}\.(js|css)$/.test(file)) {
        res.setHeader('Cache-Control', 'public, max-age=31536000, immutable');
      }
    },
  }),
);

// 3. Everything else is the single-page app.
app.use((_req, res) => {
  res.setHeader('Cache-Control', 'no-cache');
  res.sendFile(path.join(STATIC_DIR, 'index.html'));
});

app.listen(PORT, () => {
  console.log(`Contacts UI on http://localhost:${PORT}  (static: ${STATIC_DIR}, API: ${API_URL})`);
});
