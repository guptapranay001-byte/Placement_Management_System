# System Architecture

## Monorepo Layout
- `backend/`: Java 21 + Spring Boot 3.5.7 Modular Monolith REST API (`com.placement`)
- `frontend/`: React 19 + Vite + Tailwind CSS Single-Page Application
- `database/`: MySQL 8 reference schema (`schema.sql`), migration scripts (`migrations/`), and setup notes
- `docs/`: Architecture, setup, role permissions, placement workflow, API, and database documentation

## Backend Modular Monolith (`com.placement`)
Each business feature is isolated in its own package with `controller`, `service`, `repository`, `entity`, and `dto` layers:

- `auth` & `security`: Portal-based authentication, JWT issuance/validation, rotating refresh tokens, institutional email policy (`@jecrc.ac.in`), optional email OTP verification, first-admin bootstrap, `AdminScopeResolver`, and `BranchAccessService`
- `admin`: `SUPER_ADMIN` management of `BRANCH_ADMIN` accounts
- `student`: Student profiles, academic records, skills, certifications, profile completion, and admin verification
- `company`: Company profiles, recruiter contact info, verification workflow, and account activation/deactivation
- `placement`: Placement drives, 8-branch validation, eligibility calculator (`DriveEligibilityCalculator`), and `PlacementDriveClosureScheduler`
- `resume`: Versioned private PDF resume storage outside static web resources
- `application`: Eligibility-gated drive applications, status transitions, and student withdrawals
- `interview`: Interview scheduling, conflict checks, and evaluation feedback
- `offer`: Offer creation, private offer-letter storage, expiry scheduler, and acceptance policies
- `notification`: `AFTER_COMMIT` event-driven in-app notifications, announcements, and optional SMTP alerts
- `dashboard` & `analytics`: Role-scoped dashboards and `SUPER_ADMIN` placement analytics
- `attendance`: Drive attendance tracking per application
- `preparation`: Student preparation resources and progress tracking

### Module Communication Rules
1. **Strict Repository Ownership**: Modules never inject another module's JPA repository directly; cross-module calls go through `@Service` boundaries.
2. **Synchronous Service Calls**: Used for transactional validation (e.g., `application` checking eligibility via `student`, `placement`, and `resume`).
3. **In-Process Domain Events**: Workflow modules emit Spring events handled after commit (`@TransactionalEventListener(AFTER_COMMIT)`) by `notification`.

## Frontend Architecture (`frontend/src`)
- **Routing (`src/routes/AppRoutes.jsx`)**: Portal login/register routes and role-guarded layouts (`ProtectedRoute` + `DashboardLayout` + `Sidebar`).
- **Auth State (`src/context/AuthContext.jsx`)**: Hydrates authenticated `user`, `role`, and `branch` from `/api/v1/auth/me` rather than trusting unverified `localStorage` metadata.
- **API Client (`src/services/api.js`)**: Attaches Bearer JWT tokens on requests and serializes 401 token refreshes via `/api/v1/auth/refresh`.
- **Feature Modules (`src/features/*`, `src/pages/*`)**: Role-specific views with pure formatting/validation utilities tested via `node --test frontend/tests/*.mjs`.
