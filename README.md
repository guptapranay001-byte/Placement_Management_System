# PlaceTrack — JECRC Foundation Placement Management System

**PlaceTrack** is a full-stack campus placement management platform built for **JECRC Foundation** using a **Modular Monolith** backend (**Java 21 + Spring Boot 3.5.7 + MySQL**) and an independent **React 19 + Vite + Tailwind CSS** frontend. It centralizes student verification, department-scoped administration, company onboarding, placement drive lifecycles, eligibility evaluation, applications, interviews, offers, attendance, notifications, and placement analytics.

---

## Table of Contents

- [A. Project Overview](#a-project-overview)
- [B. Technology Stack](#b-technology-stack)
- [C. Implemented Features by Role](#c-implemented-features-by-role)
- [D. Institutional Branch Structure](#d-institutional-branch-structure)
- [E. Architecture & Directory Structure](#e-architecture--directory-structure)
- [F. Installation & Setup](#f-installation--setup)
- [G. Running the Project](#g-running-the-project)
- [H. API & Swagger Documentation](#h-api--swagger-documentation)
- [I. Database & Migrations](#i-database--migrations)
- [J. Testing](#j-testing)
- [K. Security](#k-security)
- [Related Documentation](#related-documentation)

---

## A. Project Overview

PlaceTrack replaces fragmented placement spreadsheets and manual eligibility checks with a role-isolated, audit-ready portal:

* **Departmental Data Isolation**: `BRANCH_ADMIN` users manage students and view placement drives strictly within their assigned JECRC Foundation department branch, while `SUPER_ADMIN` oversees global operations.
* **Authoritative Eligibility & Institutional Identity**: Student branches are derived from institutional `@jecrc.ac.in` emails during registration and enforced server-side across student profiles, open drives, eligibility checks, and applications.
* **End-to-End Recruitment Lifecycle**: Supports company verification, drive creation and automatic deadline closure, student applications, interview scheduling and feedback, offer letter generation and expiry, attendance tracking, and analytics.

Major user roles: `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, and `COMPANY`.

---

## B. Technology Stack

| Layer | Technologies & Verified Versions |
| :--- | :--- |
| **Backend** | Java `21`, Spring Boot `3.5.7`, Spring Web, Spring Data JPA / Hibernate, Spring Security, JJWT (`0.12.6`), Bean Validation, Spring Mail, Springdoc OpenAPI (`2.8.13`), MySQL Connector/J, Lombok, Maven, H2 (`test` profile) |
| **Frontend** | React (`^19.1.0`), Vite (`^6.3.0`), React Router (`^7.5.0`), Axios (`^1.9.0`), Tailwind CSS (`^4.1.0`), Lucide React (`^0.511.0`), Node.js built-in test runner (`node --test`) |
| **Database** | MySQL `8.x` (`placement_management` schema) |

---

## C. Implemented Features by Role

| Role | Implemented Capabilities |
| :--- | :--- |
| **`SUPER_ADMIN`** | Create and manage `BRANCH_ADMIN` accounts (`/api/v1/admin/users`); create/manage/verify/delete students across all 8 branches; manage/verify/activate/deactivate companies; create/edit/publish/close/delete placement drives with multi-branch selection; oversee applications, interviews, offers, attendance, announcements, notifications, dashboards, and analytics reports |
| **`BRANCH_ADMIN`** | Assigned-branch operational management (fail-closed `User.branch`): student management (list, create, edit, verification/placement status, same-branch resume view/download; no deletion); read-only branch-eligible drives; view/update branch applications; schedule/reschedule/update/feedback on branch interviews (no deletion); read-only branch offers; view/mark/update branch attendance (no deletion); branch-scoped announcements; branch-scoped dashboard & analytics; notifications (no company, drive, or admin management) |
| **`STUDENT`** | Institutional email registration (`@jecrc.ac.in`), portal login, profile & academic record management, versioned PDF resume management, branch-scoped open placement drives, direct drive details, live eligibility evaluation, application submission/tracking/withdrawal, interviews, offers, attendance, and notifications |
| **`COMPANY`** | Company registration and portal login, company profile & recruiter information management, viewing drive applicants, updating application review statuses, scheduling interviews & submitting evaluation feedback, releasing offers & uploading offer letters, company dashboard, and notifications |

---

## D. Institutional Branch Structure

PlaceTrack enforces **exactly eight** official JECRC Foundation department branches:

`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`

* `CSE` and `CSAI` are independent branches and are never merged.
* `AI` is **not** an independent branch and is rejected across institutional email validation, Branch Admin management, and placement drive creation/updates.
* `BRANCH_ADMIN` scope is resolved from authenticated database records (`User.branch`).
* `STUDENT` branch is derived automatically from institutional email format (`name.branchYY@jecrc.ac.in`) at registration and cannot be overridden by client parameters.
* University registration (`@jecrcu.edu.in`) is disabled by default (`AUTH_UNIVERSITY_EMAIL_ENABLED=false`).

---

## E. Architecture & Directory Structure

PlaceTrack is structured as a **Modular Monolith** in `backend/` paired with an independent SPA in `frontend/`. Backend modules communicate through `@Service` boundaries and `AFTER_COMMIT` domain events (`notification`), while React communicates with Spring Boot exclusively over `/api/v1/**` REST APIs using Bearer JWT authentication and rotating refresh tokens.

```text
Placement_Management_System_HCL/
├── README.md
├── .env.example
├── backend/
│   ├── pom.xml
│   ├── .env.example
│   └── src/
│       ├── main/java/com/placement/
│       │   ├── admin/          # Super Admin Branch Admin management
│       │   ├── analytics/      # Placement KPIs, trends & package analytics
│       │   ├── application/    # Drive applications & lifecycle transitions
│       │   ├── attendance/     # Drive attendance tracking
│       │   ├── auth/           # Portal auth, JWT, institutional email, OTP, bootstrap
│       │   ├── common/         # Global exception handler, ApiResponse, PagedResponse
│       │   ├── company/        # Company profiles, verification & account activation
│       │   ├── config/         # Security, CORS, OpenAPI, Scheduling, Properties
│       │   ├── dashboard/      # Role-specific dashboards
│       │   ├── interview/      # Interview scheduling & feedback
│       │   ├── notification/   # In-app notifications & announcements
│       │   ├── offer/          # Job offers, PDF offer letters & expiry scheduler
│       │   ├── placement/      # Placement drives, eligibility & auto-closure scheduler
│       │   ├── resume/         # Versioned PDF resume storage
│       │   ├── security/       # UserPrincipal, AdminScopeResolver, BranchAccessService
│       │   └── student/        # Student profiles, academics & verification
│       ├── main/resources/application.properties
│       └── test/               # H2-isolated unit, WebMvc, OpenAPI & integration tests
├── frontend/
│   ├── package.json
│   ├── vite.config.js
│   ├── .env.example
│   ├── src/
│   │   ├── components/         # Shared layout, navbar, sidebar, ProtectedRoute, StatusBadge
│   │   ├── context/            # AuthContext, NotificationContext
│   │   ├── features/           # Role & domain UI components and helpers
│   │   ├── pages/              # Role-specific pages (admin, student, company, auth)
│   │   ├── routes/             # AppRoutes.jsx
│   │   ├── services/           # Axios client (api.js) & API service modules
│   │   └── utils/              # apiError.js, roleRoutes.js, tokenStorage.js
│   └── tests/                  # Node unit & contract tests (*.mjs)
├── database/
│   ├── README.md
│   ├── schema.sql              # Reference MySQL 8 schema
│   ├── schema_migration_history.sql # Optional manual migration ledger DDL pattern
│   └── migrations/             # Historical Phase 1–3 scripts & reusable PT-014/PT-021 index migrations
└── docs/
    ├── api-documentation.md
    ├── architecture.md
    ├── database-design.md
    ├── placement-drive-workflow.md
    ├── role-permissions.md
    └── setup-guide.md
```

See [docs/architecture.md](docs/architecture.md) for detailed module and security boundaries.

---

## F. Installation & Setup

### Prerequisites
* **Java**: JDK `21`
* **Maven**: `3.9+`
* **Node.js & npm**: Node `20+` (verified with Node `v26.7.0` and npm)
* **MySQL**: `8.x` running locally on port `3306`

### 1. Create the MySQL Database
```sql
CREATE DATABASE IF NOT EXISTS placement_management;
```

### 2. Configure Environment Variables
Copy `.env.example` to `backend/.env` (or project root `.env`) and `frontend/.env.example` to `frontend/.env`:

```bash
cp .env.example backend/.env
cp frontend/.env.example frontend/.env
```

Set local secrets (never commit `.env` files):
* `DB_URL=jdbc:mysql://localhost:3306/placement_management`
* `DB_USERNAME=<your-mysql-username>`
* `DB_PASSWORD=<your-mysql-password>`
* `JWT_SECRET=<base64-encoded-256bit-secret>` (generate with `openssl rand -base64 64`)

### 3. Install Frontend Dependencies
```bash
npm --prefix frontend install
```

For full environment variable reference and optional SMTP / Admin bootstrap configuration, see [docs/setup-guide.md](docs/setup-guide.md).

---

## G. Running the Project

### Start Backend (`http://localhost:8080`)
```bash
mvn -f backend/pom.xml spring-boot:run
```
`application.properties` defaults to `spring.jpa.hibernate.ddl-auto=${JPA_DDL_AUTO:validate}` so startup validates entity mappings against MySQL without modifying schema.

### Start Frontend (`http://localhost:5173`)
```bash
npm --prefix frontend run dev
```

### Build Frontend for Production
```bash
npm --prefix frontend run build
```

---

## H. API & Swagger Documentation

* **Swagger UI**: `http://localhost:8080/swagger-ui.html`
* **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`
* **Markdown Reference**: [docs/api-documentation.md](docs/api-documentation.md)

---

## I. Database & Migrations

* **Schema**: `placement_management` (MySQL 8.x).
* **Reference DDL**: [`database/schema.sql`](database/schema.sql) and [`database/README.md`](database/README.md).
* **Table Ownership**: Documented in [docs/database-design.md](docs/database-design.md).
* **Migrations** (`database/migrations/` — see [`database/README.md`](database/README.md) for full classification and verification steps):
  * *Historical, data-dependent reconciliation (do not run on fresh DBs or blindly rerun)*: `phase1_branch_reconciliation.sql`, `phase2_admin_hierarchy.sql` (`_rollback.sql`), `phase3_branch_ai_to_aids.sql` (`_rollback.sql`)
  * *Reusable, idempotent additive indexes (safe to rerun)*: `phase7b_pt014_indexes.sql` (`_rollback.sql`), `phase7c_pt021_indexes.sql` (`_rollback.sql`)
  * *Forward-only schema extensions*: `phase7d_pt016_application_cancelled_status.sql` (required before `PT-016`), `phase7e_google_oauth.sql` (required before Phase 7E Google OAuth; guarded `_rollback.sql` aborts if `google_subject_id` rows exist)
  * *Optional manual ledger pattern (no Flyway/Liquibase)*: [`database/schema_migration_history.sql`](database/schema_migration_history.sql)
* **Safe Workflow**: `application.properties` defaults to `spring.jpa.hibernate.ddl-auto=${JPA_DDL_AUTO:validate}` (`application-test.properties` retains `create-drop` for isolated H2 tests). All schema, constraint, and index changes must use reviewed, versioned SQL migrations after a `mysqldump` backup—not Hibernate `ddl-auto=update`. Never run unreviewed destructive DDL on live data.

---

## J. Testing

| Target | Command | Notes |
| :--- | :--- | :--- |
| **Backend (All Tests)** | `mvn -f backend/pom.xml test` | Uses isolated in-memory H2 (`test` profile); never touches live MySQL |
| **Frontend (Unit/Contract)** | `node --test frontend/tests/*.mjs` | Runs Node test suites under `frontend/tests/` |
| **Frontend (Prod Build)** | `npm --prefix frontend run build` | Verifies Vite bundling and module resolution |

---

## K. Security

* **Stateless JWT + Rotating Refresh Tokens**: Short-lived access tokens (`Authorization: Bearer <token>`) paired with hashed, database-backed refresh tokens revoked on logout or deactivation.
* **Password Hashing**: BCrypt password encoding via Spring Security `PasswordEncoder`.
* **Role-Based Access Control**: Separate `/student/login`, `/company/login`, and `/admin/login` portals with server-side `@PreAuthorize` enforcement and JWT-to-DB role validation.
* **Database-Backed Branch Isolation**: `AdminScopeResolver` and `BranchAccessService` resolve `SUPER_ADMIN` / `BRANCH_ADMIN` scope from the database on every request (fail-closed).
* **Company Verification & Account Status**: Only `VERIFIED` companies with enabled user accounts can host open placement drives.
* **Secret Handling**: Secrets (`JWT_SECRET`, `DB_PASSWORD`, SMTP credentials, `GOOGLE_CLIENT_SECRET`) are loaded from `.env` / environment variables and excluded via `.gitignore`.
* **Optional Google OAuth 2.0 (Disabled by Default)**: Uses Authorization Code + PKCE (`S256`), JWKS ID-token verification, hashed single-use DB handoff codes, and strict institutional email/branch verification (`GOOGLE_OAUTH_ENABLED=false` by default; see [Setup Guide](docs/setup-guide.md)).

---

## Related Documentation

- [System Architecture](docs/architecture.md)
- [Setup & Configuration Guide](docs/setup-guide.md)
- [Role Permissions Matrix](docs/role-permissions.md)
- [Placement Drive & Application Workflow](docs/placement-drive-workflow.md)
- [REST API Documentation](docs/api-documentation.md)
- [Database Design](docs/database-design.md)
