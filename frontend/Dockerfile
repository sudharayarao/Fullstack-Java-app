# =============================================================================
# UI tier image: the Angular app, served by a small Node.js (Express) server.
# =============================================================================

# ---- Stage 1: compile Angular into plain HTML/CSS/JS -----------------------
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# "production" (default) is minified. Debug mode (docker-compose.debug.yml) passes
# "development": readable code plus source maps, so breakpoints hit your .ts files.
ARG BUILD_CONFIGURATION=production
RUN npm run build -- --configuration=$BUILD_CONFIGURATION
# Output: /app/dist/frontend/browser

# ---- Stage 2: the Node.js server plus the compiled files -------------------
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
