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
2. Apply the reference schema [`database/schema.sql`](../database/schema.sql) for a fresh setup, or apply reviewed, versioned SQL migration scripts from [`database/migrations/`](../database/migrations) against existing databases (always take a `mysqldump` backup first).
3. Runtime configuration defaults to `spring.jpa.hibernate.ddl-auto=validate` (`${JPA_DDL_AUTO:validate}`); never rely on Hibernate automatic schema updates (`update`) in shared or production databases.

## 3. Backend Configuration (`backend/.env`)
Copy `.env.example` to `backend/.env` (gitignored):
```bash
cp .env.example backend/.env
```

Key variables (see `.env.example` for all supported keys):

| Variable | Purpose | Default / Example |
| :--- | :--- | :--- |
| `DB_URL` | MySQL JDBC URL | `jdbc:mysql://localhost:3306/placement_management` |
| `DB_USERNAME` | MySQL username | `root` |
| `DB_PASSWORD` | MySQL password | `<your-mysql-password>` |
| `JWT_SECRET` | Base64 256-bit+ HMAC key | Generate via `openssl rand -base64 64` |
| `CORS_ALLOWED_ORIGINS` | Allowed frontend origins | `http://localhost:3000,http://localhost:5173,http://localhost:5174` |
| `AUTH_FOUNDATION_EMAIL_ENABLED` | Allow `@jecrc.ac.in` registration | `true` |
| `AUTH_UNIVERSITY_EMAIL_ENABLED` | Allow `@jecrcu.edu.in` registration | `false` |
| `AUTH_OTP_VERIFICATION_REQUIRED` | Require email OTP on student signup | `false` |
| `DRIVE_CLOSURE_SCHEDULER_ENABLED` | Auto-close expired `OPEN` drives | `true` |
| `DRIVE_CLOSURE_CHECK_INTERVAL_MS` | Drive closure scheduler delay (ms) | `60000` |
| `APPLICATION_REQUIRE_ACTIVE_RESUME` | Require active resume to apply | `false` |
| `OFFER_EXPIRY_SCHEDULER_ENABLED` | Auto-expire past-due offers | `true` |

### First `SUPER_ADMIN` Bootstrap (Optional, One-Time)
Public admin registration does not exist. For initial setup only, set in `backend/.env`:
- `ADMIN_BOOTSTRAP_ENABLED=true`
- `ADMIN_BOOTSTRAP_FULL_NAME=<admin-name>`
- `ADMIN_BOOTSTRAP_EMAIL=<admin-email>`
- `ADMIN_BOOTSTRAP_PASSWORD=<strong-password>`

Start the backend once to seed the initial `SUPER_ADMIN`, then reset `ADMIN_BOOTSTRAP_ENABLED=false`.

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
