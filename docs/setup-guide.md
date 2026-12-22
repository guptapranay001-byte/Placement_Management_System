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
