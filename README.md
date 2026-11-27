# MiniPay

A mobile-money style wallet: **sign up with an email code, add money, send, receive (request money), withdraw**, with
an admin back office. Installable as a PWA. A LoopingBinary project, at https://minipay.loopingbinary.com

- **Backend:** Java 21 · Spring Boot 3.3 · Spring Security (BCrypt, JWT in an HttpOnly cookie) · JPA · Flyway ·
  PostgreSQL (H2 locally). Double-entry ledger, row locks, idempotency keys.
- **Frontend:** Next.js 16 · React 19 · TypeScript · Motion animations · PWA (manifest, service worker, app lock).
- **Ops:** Docker (multi-stage, non-root) · Kubernetes manifests (`k8s/`) · GitHub Actions → DigitalOcean.
- **Pricing:** 2% on collections (top-ups) and payouts (withdrawals); transfers are free.
- **Limits:** withdrawals 1,000 to 500,000 XAF each; deposits any amount (5,000,000 safety cap per transaction).
- Top-ups and withdrawals are **simulated** (sandbox) until a real payment provider is connected.

## Run it locally

Terminal 1, the backend (ready after about 40 s):
```bash
export JAVA_HOME=~/tools/jdk-21.0.13.1+2/Contents/Home
export PATH=$JAVA_HOME/bin:$PATH
./mvnw spring-boot:run
```
Terminal 2, the app:
```bash
cd frontend
npm install
npm run dev
```
Open http://localhost:3000. Without `RESEND_API_KEY`, email codes are printed in the backend terminal.

Run everything as in production (Postgres + both images) with Docker:
```bash
cp .env.example .env
docker compose up --build
```

## Tests
```bash
./mvnw test                              # 29 tests
./mvnw test -Dtest=SecurityAttackTest    # just the 17 attack tests
```

## Pages
`/` landing · `/signup` · `/login` · `/wallet` home · `/wallet/stats` statistics · `/admin` overview ·
`/admin/users` · `/admin/transactions` · `/offline`

## API
All endpoints except `/api/auth/*` and `/api/fees` need the `mp_session` cookie. Money-moving POSTs need an
`Idempotency-Key` header (8 to 50 characters: letters, digits, `-` or `_`).

| Method | Path | Notes |
|---|---|---|
| POST | `/api/auth/signup` | `fullName, email, phone, password, pin, currency` → 202, code emailed |
| POST | `/api/auth/verify-email` | `identifier, code` → signs in |
| POST | `/api/auth/resend-code` | `identifier` (once a minute) |
| POST | `/api/auth/login` | `identifier, password` (403 + `maskedEmail` if not verified) |
| POST | `/api/auth/logout` | |
| POST | `/api/auth/forgot-password` | `identifier` → code emailed (always 202) |
| POST | `/api/auth/reset-password` | `identifier, code, newPassword` |
| GET | `/api/fees` | fee percentages and limits |
| GET | `/api/me` | profile, role, wallet balance |
| POST | `/api/session/unlock` | `pin`: app lock |
| POST | `/api/session/forgot-pin` | emails a code to the account's address |
| POST | `/api/session/reset-pin` | `code, newPin`: sets a new PIN and clears any lockout |
| POST | `/api/wallet/deposits` | `amount, channel (MTN_MOMO, ORANGE_MONEY, CARD), account` |
| POST | `/api/wallet/withdrawals` | `amount, channel (MTN_MOMO, ORANGE_MONEY, BANK), account, pin` |
| POST | `/api/wallet/transfers` | `recipient (email/phone), amount, note, pin` |
| GET | `/api/wallet/recipients?q=` | look up a recipient by phone or email |
| GET | `/api/wallet/activity?limit=` | history with fees and running balance |
| GET | `/api/wallet/stats?tz=` | in/out per period and the last 6 months |
| GET/POST | `/api/requests` | list / create a money request |
| POST | `/api/requests/{id}/pay`, `/decline`, `/cancel` | |
| GET | `/api/admin/overview?currency=` | admin only |
| GET | `/api/admin/users?q=`, `/api/admin/transactions?type=` | admin only |
| POST | `/api/admin/users/{id}/freeze`, `/unfreeze` | admin only |

Errors are RFC 7807 problem+json: 400 invalid · 401 not signed in · 403 wrong PIN, frozen or not allowed · 404 ·
409 conflict · 422 insufficient funds · 423 PIN locked · 429 too soon.

## Deploy
- **DigitalOcean droplet with Nginx (live):** see [deploy/droplet/README.md](deploy/droplet/README.md).
- **Kubernetes (DOKS):** manifests in `k8s/`.

## Production settings (environment variables)
`SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `MINIPAY_SESSION_SECRET` (32+ random
characters), `MINIPAY_ADMIN_EMAIL`, `MINIPAY_ADMIN_PASSWORD` (12+ characters), `RESEND_API_KEY`, `EMAIL_FROM`.
See `deploy/droplet/.env.example`.
