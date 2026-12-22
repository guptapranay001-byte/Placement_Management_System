# System Architecture

## Monorepo Layout
- `backend/`: Java 21 + Spring Boot 3.5.7 Modular Monolith REST API (`com.placement`)
- `frontend/`: React 19 + Vite + Tailwind CSS Single-Page Application
- `database/`: MySQL 8 reference schema (`schema.sql`), versioned SQL migration scripts (`migrations/`), and setup notes (`ddl-auto=validate` workflow)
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
- `dashboard` & `analytics`: Role-scoped dashboards and placement analytics (`SUPER_ADMIN` global; `BRANCH_ADMIN` assigned-branch only)
- `attendance`: Drive attendance tracking per application

### Admin Scope & Authorization Model (`AdminScopeResolver` & `BranchAccessService`)
- **`SUPER_ADMIN` Scope**: Global access across all 8 official branches (`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`), plus exclusive authority over `BRANCH_ADMIN` accounts, company management/verification, placement drive CRUD/status, offer mutations, interview deletion, attendance deletion, and system-wide notification logs.
- **`BRANCH_ADMIN` Scope**: Strictly single-branch operational access resolved from the database (`User.branch`) on every request via `AdminScopeResolver` and enforced by `BranchAccessService`.
  - **Permitted (Assigned Branch Only)**: Student management & resume reading, read-only drive viewing, application review/status updates, interview scheduling/rescheduling/status/feedback, read-only offer viewing & letter download, attendance viewing/marking/updating, branch-scoped announcements, and branch-scoped dashboard/analytics.
  - **Restricted (`403 Forbidden`)**: Cannot delete interviews, delete attendance records, create/modify/release/withdraw/delete offers, create/edit/delete/change status of placement drives, manage/verify companies, or manage other administrators.
  - **Fail-Closed Behaviour**: Missing `BRANCH_ADMIN` branch context fails closed (`403`), and explicit cross-branch IDs or query filters return `403 Forbidden`.

### Module Communication Rules
1. **Strict Repository Ownership**: Modules never inject another module's JPA repository directly; cross-module calls go through `@Service` boundaries.
2. **Synchronous Service Calls**: Used for transactional validation (e.g., `application` checking eligibility via `student`, `placement`, and `resume`).
3. **In-Process Domain Events**: Workflow modules emit Spring events handled after commit (`@TransactionalEventListener(AFTER_COMMIT)`) by `notification`.

## Frontend Architecture (`frontend/src`)
- **Routing (`src/routes/AppRoutes.jsx`)**: Portal login/register routes and role-guarded layouts (`ProtectedRoute` + `DashboardLayout` + `Sidebar`).
- **Auth State (`src/context/AuthContext.jsx`)**: Hydrates authenticated `user`, `role`, and `branch` from `/api/v1/auth/me` rather than trusting unverified `localStorage` metadata.
- **API Client (`src/services/api.js`)**: Attaches Bearer JWT tokens on requests and serializes 401 token refreshes via `/api/v1/auth/refresh`.
- **Feature Modules (`src/features/*`, `src/pages/*`)**: Role-specific views with pure formatting/validation utilities tested via `node --test frontend/tests/*.mjs`.
