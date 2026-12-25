# Setup & Configuration Guide

## 1. Prerequisites
- **Java**: JDK 21
- **Maven**: 3.9+
- **Node.js & npm**: Node 20+
- **MySQL**: MySQL 8.x running on `localhost:3306`

## 2. Database Setup
1. Create the MySQL schema:
   ```sql
   CREATE DATABASE IF NOT EXISTS placement_management;
   ```
2. For a **fresh empty database**, apply [`database/schema.sql`](../database/schema.sql) (which already includes PT-002 restrictive foreign keys, `ApplicationStatus.CANCELLED`, plus PT-014 and PT-021 indexes). Do **not** execute historical Phase 1–3 reconciliation scripts on a fresh database. For **existing databases**, follow the classification table and backup/verification procedure in [`database/README.md`](../database/README.md) before applying any script from [`database/migrations/`](../database/migrations) — in particular, apply [`database/migrations/phase7d_pt016_application_cancelled_status.sql`](../database/migrations/phase7d_pt016_application_cancelled_status.sql) **before** starting the updated `PT-016` backend against an existing database. Optionally create the manual tracking table via [`database/schema_migration_history.sql`](../database/schema_migration_history.sql).
3. Runtime configuration defaults to `spring.jpa.hibernate.ddl-auto=validate` (`${JPA_DDL_AUTO:validate}`); never rely on Hibernate automatic schema updates (`update`) in shared or production databases. The `test` profile retains `create-drop` strictly for isolated in-memory H2 tests.

## 3. Backend Configuration (`backend/.env`)
Copy `.env.example` to `backend/.env` (gitignored):
```bash
cp .env.example backend/.env
```

Key variables (see `.env.example` for all supported keys):

| Variable | Purpose | Default / Example |
| :--- | :--- | :--- |
| `DB_URL` | MySQL JDBC URL | `jdbc:mysql://localhost:3306/placement_management` |
| `DB_USERNAME` | MySQL username (`root` for local dev only; required with no default in `prod` profile) | `root` (dev) / `placetrack_app` (`prod`) |
| `DB_PASSWORD` | MySQL password | `<your-mysql-password>` |
| `JWT_SECRET` | Base64 256-bit+ HMAC key | Generate via `openssl rand -base64 64` |
| `CORS_ALLOWED_ORIGINS` | Allowed frontend origins | `http://localhost:3000,http://localhost:5173,http://localhost:5174` |
| `AUTH_FOUNDATION_EMAIL_ENABLED` | Allow `@jecrc.ac.in` registration | `true` |
| `AUTH_UNIVERSITY_EMAIL_ENABLED` | Allow `@jecrcu.edu.in` registration | `false` |
| `AUTH_OTP_VERIFICATION_REQUIRED` | Require email OTP on student signup (`true` required in production / `prod` profile) | `false` (dev) / `true` (`prod`) |
| `AUTH_OTP_SECRET` | Optional dedicated HMAC secret for OTP hashing (falls back to `JWT_SECRET` when unset/blank) | Unset (falls back to `JWT_SECRET`) |
| `MAIL_HOST` / `MAIL_PORT` | SMTP server host and port (required when OTP verification is enabled) | e.g. `smtp.gmail.com` / `587` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP credentials and default sender address (`AUTH_OTP_EMAIL_FROM` optional override) | Required for SMTP delivery |
| `MAIL_SMTP_STARTTLS` / `MAIL_SMTP_STARTTLS_REQUIRED` | Enable and enforce SMTP STARTTLS (`prod` enforces `required=true` to prevent plaintext fallback) | `true` / `false` (dev), `true` (`prod`) |
| `DRIVE_CLOSURE_SCHEDULER_ENABLED` | Auto-close expired `OPEN` drives | `true` |
| `DRIVE_CLOSURE_CHECK_INTERVAL_MS` | Drive closure scheduler delay (ms) | `60000` |
| `APPLICATION_REQUIRE_ACTIVE_RESUME` | Require active resume to apply | `false` |
| `OFFER_EXPIRY_SCHEDULER_ENABLED` | Auto-expire past-due offers | `true` |
| `GOOGLE_OAUTH_ENABLED` | Enable optional Google OAuth 2.0 student sign-in (`false` by default) | `false` |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | Google Cloud OAuth 2.0 client credentials (backend-only; never expose in frontend) | Empty unless enabled |
| `GOOGLE_REDIRECT_URI` | Backend OAuth callback URI registered in Google Cloud Console | `http://localhost:8080/api/v1/auth/oauth2/google/callback` |
| `GOOGLE_OAUTH_FRONTEND_CALLBACK_URL` | Frontend callback route receiving the `#code=` handoff fragment | `http://localhost:5173/auth/oauth2/callback` |

### First `SUPER_ADMIN` Bootstrap (Optional, One-Time)
Public admin registration does not exist. For initial setup only, set in `backend/.env`:
- `ADMIN_BOOTSTRAP_ENABLED=true`
- `ADMIN_BOOTSTRAP_FULL_NAME=<admin-name>`
- `ADMIN_BOOTSTRAP_EMAIL=<admin-email>`
- `ADMIN_BOOTSTRAP_PASSWORD=<strong-password>`

Start the backend once to seed the initial `SUPER_ADMIN`, then reset `ADMIN_BOOTSTRAP_ENABLED=false`.

### Production Hardening (`--spring.profiles.active=prod`)
- **Least-Privilege Database Account**: The `prod` profile sets `spring.datasource.username=${DB_USERNAME}` with no default, so startup fails fast if `DB_USERNAME` is omitted. Create a dedicated MySQL application account (e.g., `placetrack_app`) instead of `root` with only DML permissions required under `ddl-auto=validate`:
  ```sql
  CREATE USER 'placetrack_app'@'%' IDENTIFIED BY '<strong-password>';
  GRANT SELECT, INSERT, UPDATE, DELETE ON placement_management.* TO 'placetrack_app'@'%';
  FLUSH PRIVILEGES;
  ```
- **Enforced SMTP STARTTLS**: The `prod` profile sets `mail.smtp.starttls.enable=true` and `mail.smtp.starttls.required=true` so JavaMail refuses to fall back to unencrypted SMTP connections. Use an SMTP server supporting STARTTLS (typically port `587`).
- **Strict API CSP**: When Swagger UI is disabled (default and `prod`), `Content-Security-Policy` omits `'unsafe-inline'` from `script-src` and `style-src`.

### Optional Google OAuth 2.0 Setup (Phase 7E, Disabled by Default)
1. **Database Migration**: Before enabling or deploying Phase 7E against an existing database, apply [`database/migrations/phase7e_google_oauth.sql`](../database/migrations/phase7e_google_oauth.sql) (see [`database/README.md`](../database/README.md)).
2. **Google Cloud Console Configuration**:
   - **OAuth Consent Screen**: Configure as **External** (or **Internal** if using a Google Workspace domain for `jecrc.ac.in`), with scopes `openid`, `email`, and `profile`.
   - **Authorized JavaScript Origins**:
     - Local: `http://localhost:5173`
     - Production: `https://<your-frontend-domain>`
   - **Authorized Redirect URIs** (backend callback only):
     - Local: `http://localhost:8080/api/v1/auth/oauth2/google/callback`
     - Production: `https://<your-api-domain>/api/v1/auth/oauth2/google/callback`
3. **Backend Environment (`backend/.env` or Prod Secret Manager)**:
   - Set `GOOGLE_OAUTH_ENABLED=true`, `GOOGLE_CLIENT_ID=<client-id>`, `GOOGLE_CLIENT_SECRET=<client-secret>`, `GOOGLE_REDIRECT_URI=<backend-callback-uri>`, and `GOOGLE_OAUTH_FRONTEND_CALLBACK_URL=<frontend-origin>/auth/oauth2/callback`.
   - Never place `GOOGLE_CLIENT_SECRET` in `frontend/.env`, tracked config files, or client code.
4. **Account Linking & Institutional Rules**:
   - `STUDENT` sign-in/provisioning requires an eligible `@jecrc.ac.in` (or `@jecrcu.edu.in` when enabled) institutional email; personal `@gmail.com` and legacy `AI` branch emails are rejected.
   - Existing verified accounts (`email_verified = true`) link once on matching normalized email; unverified accounts (`email_verified = false`) are never auto-linked; conflicting `google_subject_id` values are rejected.
   - `ADMIN` and `COMPANY` accounts are never auto-provisioned via Google OAuth.
5. **Troubleshooting**:
   - *Button hidden on login*: Verify `GOOGLE_OAUTH_ENABLED=true` on the backend and that `/api/v1/auth/oauth2/google/authorize` returns `302` rather than `403`.
   - *`invalid_oauth_state`*: Ensure cookies are enabled, clock skew is minimal, and `GOOGLE_REDIRECT_URI` matches the exact backend host/port.
   - *`institutional_or_token_rejected`*: Confirm the Google account uses an allowed JECRC institutional email format (`name.branchYY@jecrc.ac.in`).

## 4. Frontend Configuration (`frontend/.env`)
```bash
cp frontend/.env.example frontend/.env
npm --prefix frontend install
```
Variables in `frontend/.env.example`:
- `VITE_API_BASE_URL=http://localhost:8080/api/v1`
- `VITE_ENABLE_UNIVERSITY_EMAIL=false`

## 5. Start & Verify
```bash
# 1. Run backend tests (H2 in-memory; never touches MySQL)
mvn -f backend/pom.xml test

# 2. Start backend against MySQL (uses default ddl-auto=validate via application.properties)
mvn -f backend/pom.xml spring-boot:run

# 3. Run frontend tests & start dev server
node --test frontend/tests/*.mjs
npm --prefix frontend run dev
```
- Frontend: `http://localhost:5173`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

## 6. Production Reverse Proxy & SPA Deployment (PROD-01 / PROD-02)

### Reverse Proxy & Google OAuth Cookie Security (PROD-01)
- `application-prod.properties` enables `server.forward-headers-strategy=framework` so Spring's `ForwardedHeaderFilter` honors `X-Forwarded-Proto: https` when TLS is terminated at a reverse proxy (e.g., Nginx or a cloud load balancer).
- This ensures `request.isSecure()` evaluates to `true` and `GoogleOAuthService` sets the `Secure` attribute on the `pms_oauth_state` cookie (`HttpOnly; Secure; SameSite=Lax`) without weakening state, nonce, or PKCE protections.
- **Required Reverse-Proxy Rules**:
  1. Strip or overwrite any untrusted incoming `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Forwarded-Host`, and `Forwarded` headers from external clients.
  2. Set `X-Forwarded-Proto $scheme` (which must be `https` in production) and `X-Forwarded-For $remote_addr` (or append safely at the edge).
  3. Only allow backend `:8080` to be reached from the trusted proxy network/loopback; when running behind a trusted proxy, set `AUTH_RATE_LIMIT_TRUST_FORWARDED_HEADERS=true` and `AUTH_RATE_LIMIT_TRUSTED_PROXIES=<proxy-ip-or-cidr>` so `AuthRateLimiterService` keys on the real client IP.

### Frontend Production Build & SPA Fallback (PROD-02)
- Build the static bundle with the production API base URL (`https://<api-domain>/api/v1`):
  ```bash
  VITE_API_BASE_URL=https://<api-domain>/api/v1 npm --prefix frontend run build
  ```
- `VITE_API_BASE_URL` is a build-time public configuration value; never place backend secrets (`JWT_SECRET`, `AUTH_OTP_SECRET`, `MAIL_PASSWORD`, `GOOGLE_CLIENT_SECRET`, `DB_PASSWORD`) in `frontend/.env`.
- **Required Web Server / Proxy Rules**:
  - Proxy `/api/` requests directly to the Spring Boot backend (never rewrite `/api/*` to `index.html`).
  - Serve static assets (`/assets/*`) directly.
  - Fall back unknown client-side routes (e.g., `/student/verify-email`, `/auth/oauth2/callback`) to `/index.html`.
- Example Nginx server block:
  ```nginx
  server {
      listen 443 ssl http2;
      server_name <frontend-domain>;

      root /var/www/placetrack/dist;
      index index.html;

      location /api/ {
          proxy_pass http://127.0.0.1:8080;
          proxy_set_header Host $host;
          proxy_set_header X-Real-IP $remote_addr;
          proxy_set_header X-Forwarded-For $remote_addr;
          proxy_set_header X-Forwarded-Proto https;
          proxy_set_header Forwarded "";
      }

      location /assets/ {
          try_files $uri =404;
      }

      location / {
          try_files $uri $uri/ /index.html;
      }
  }
  ```

## 7. Containerized Deployment & CI/CD (PROD-03)

### Container Architecture
- **`backend/Dockerfile`:** Multi-stage Maven (`maven:3.9.9-eclipse-temurin-21-alpine`) → JRE 21 (`eclipse-temurin:21-jre-alpine`) image running as non-root user `placetrack` on port `8080` with `SPRING_PROFILES_ACTIVE=prod` and `JPA_DDL_AUTO=validate`. `backend/.env` is excluded via `.dockerignore`.
- **`frontend/Dockerfile` + `frontend/nginx.conf`:** Multi-stage Node 22 (`node:22-alpine`) Vite build → `nginx:1.27-alpine` static server with `BrowserRouter` SPA fallback (`try_files $uri $uri/ /index.html;`) and `/api/` reverse proxying to `http://backend:8080`.
- **`docker-compose.yml`:** Connects `mysql` (`8.4`), `backend`, and `frontend` on an internal bridge network (`placetrack_internal`). Neither MySQL (`3306`) nor backend (`8080`) is published publicly; only the `frontend` Nginx container binds to `127.0.0.1:${FRONTEND_PORT:-8081}:80` for an external TLS-terminating reverse proxy.

### Build & Deployment Commands
```bash
# Build images individually (pass public frontend API URL at build time)
docker build -t placetrack-backend ./backend
docker build --build-arg VITE_API_BASE_URL=https://<your-domain>/api/v1 -t placetrack-frontend ./frontend

# Validate Compose configuration without starting containers
docker compose config
```

### Required Environment Variables (Supply via External Secret Manager / Env File)
- **Database:** `MYSQL_DATABASE`, `DB_USERNAME` (non-root), `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`
- **Security & Auth:** `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, `AUTH_OTP_VERIFICATION_REQUIRED=true`, `AUTH_OTP_SECRET` (optional fallback to `JWT_SECRET`)
- **SMTP:** `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `AUTH_OTP_EMAIL_FROM`
- **Optional Google OAuth:** `GOOGLE_OAUTH_ENABLED`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`, `GOOGLE_OAUTH_FRONTEND_CALLBACK_URL`
- **Frontend Build Args:** `VITE_API_BASE_URL` (e.g., `/api/v1` when proxied through Nginx, or `https://<api-domain>/api/v1`), `VITE_ENABLE_UNIVERSITY_EMAIL`

### Persistent Volumes, Fresh Docker DB Init & Safe Upgrades
- `mysql_data` persists MySQL data files across container restarts; `resume_storage` (`/app/storage/resumes`) and `offer_letter_storage` (`/app/storage/offer-letters`) remain separate persistent volumes owned by non-root `placetrack` inside the backend container.
- **Fresh Docker MySQL Initialization:** On an empty `mysql_data` volume only, MySQL's official entrypoint executes `database/docker-init/01-init-docker-db.sh`, which validates `MYSQL_DATABASE` (defaulting to `placement_management_docker`) and applies `database/schema.sql` (mounted read-only at `/opt/placetrack/schema.sql`) targeting `${MYSQL_DATABASE}` without modifying `database/schema.sql`.
- **Why Historical Migrations Are Excluded:** `database/schema.sql` already includes all Phase 1–7E tables, restrictive FKs, PT-014/PT-021 indexes, PT-016 `CANCELLED` status, and Google OAuth schema; historical Phase 1–3 reconciliation scripts expect legacy rows and must not run on a fresh DB.
- **Volume Persistence & Recovery:** Initialization never runs automatically when `mysql_data` already exists. If an initial test bootstrap fails before completion, inspect `docker compose logs mysql`, fix the environment/config issue, and only for a failed disposable test volume reset with `docker compose down -v` before retrying. Never drop volumes holding real data.
- **Initial Admin Bootstrap (Optional & Temporary):** `ADMIN_BOOTSTRAP_ENABLED` defaults to `false`. For a brand-new isolated Docker DB requiring an initial `SUPER_ADMIN`, set `ADMIN_BOOTSTRAP_ENABLED=true` along with runtime `ADMIN_BOOTSTRAP_FULL_NAME`, `ADMIN_BOOTSTRAP_EMAIL`, and `ADMIN_BOOTSTRAP_PASSWORD` for the first startup, verify the account was created, then immediately reset `ADMIN_BOOTSTRAP_ENABLED=false` and recreate/restart the container without bootstrap credentials.
- Back up both MySQL (`mysqldump`) and the two file-storage volumes before upgrades; restore volumes with matching `placetrack` ownership when migrating hosts.
- Because `JPA_DDL_AUTO=validate` is enforced and `mysql_data` is never auto-reset, apply any new SQL migrations from [`database/migrations/`](../database/migrations/) manually after taking a backup before rolling out updated backend containers.

### Graceful Shutdown, Health Checks, Pool Sizing & Logging (PROD-04 – PROD-07)
- **Graceful Shutdown (`PROD-05`):** `application-prod.properties` sets `server.shutdown=graceful` with `spring.lifecycle.timeout-per-shutdown-phase=30s`, paired with `stop_grace_period: 35s` in `docker-compose.yml` so in-flight requests finish cleanly on container stop/restart.
- **Health Checks (`PROD-05`):** `backend` uses the existing public `GET /api/v1/health` endpoint (HTTP `200`, no Actuator exposure needed); `mysql` uses `mysqladmin ping`; `frontend` checks Nginx on `:80`.
- **HikariCP Pool Sizing (`PROD-06`):** `application-prod.properties` configures `maximum-pool-size=${DB_POOL_MAX_SIZE:15}`, `minimum-idle=${DB_POOL_MIN_IDLE:5}`, and `connection-timeout=${DB_POOL_CONNECTION_TIMEOUT_MS:20000}`, keeping 2–4 scaled instances well within MySQL's default `max_connections=151` while leaving headroom for admin/backup connections.
- **Logging & Retention (`PROD-07`):** Application logs write to container `stdout`/`stderr` at `INFO` (`WARN` for `org.springframework.web`) with `server.error.include-message=never` and `server.error.include-stacktrace=never`. `docker-compose.yml` caps local `json-file` logs (`max-size: 10m`, `max-file: 5`); attach an external log collector (e.g., Fluent Bit, Loki, or CloudWatch) for long-term retention.

### GitHub Actions CI (`.github/workflows/ci.yml`)
- Runs automatically on `pull_request` and `push` to `main`:
  - `backend-ci`: Java 21 + `mvn -B -f backend/pom.xml test` (isolated H2/Mockito) + `mvn -B -f backend/pom.xml -DskipTests package`.
  - `frontend-ci`: Node 22 + `npm --prefix frontend ci` + `node --test frontend/tests/*.test.mjs` + `npm --prefix frontend run build`.
- Never touches production credentials, live MySQL, SMTP, Google OAuth, or auto-deployment.
