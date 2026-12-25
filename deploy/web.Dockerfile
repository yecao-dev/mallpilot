# Web page + HTTPS proxy. Build from the repo root: docker build -f deploy/web.Dockerfile -t mallpilot-web .
FROM --platform=$BUILDPLATFORM node:22-alpine AS build
WORKDIR /src
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

FROM caddy:2-alpine
COPY deploy/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /src/dist /srv
