# ---------- Frontend image (Next.js) ----------
# Stage 1: install dependencies exactly as locked in package-lock.json.
FROM node:22-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci

# Stage 2: build. "output: standalone" makes Next copy only the files the server needs.
FROM node:22-alpine AS build
WORKDIR /app
COPY --from=deps /app/node_modules ./node_modules
COPY . .
# Where the Next server forwards /api/* (inside Kubernetes the ingress sends /api straight to the backend,
# so this is only used by docker-compose / local runs).
ARG BACKEND_URL=http://backend:8080
ARG NEXT_PUBLIC_SANDBOX=true
# Cap Node's heap during the build (small server with other apps running).
ENV BACKEND_URL=$BACKEND_URL NEXT_PUBLIC_SANDBOX=$NEXT_PUBLIC_SANDBOX NEXT_TELEMETRY_DISABLED=1 \
    NODE_OPTIONS=--max-old-space-size=1024
RUN npm run build

# Stage 3: tiny runtime with just Node and the standalone server.
FROM node:22-alpine AS runtime
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
COPY --from=build --chown=app:app /app/.next/standalone ./
COPY --from=build --chown=app:app /app/.next/static ./.next/static
USER 10001
EXPOSE 3000
CMD ["node", "server.js"]
