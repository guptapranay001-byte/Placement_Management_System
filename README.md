# College Placement Management System

A full-stack campus placement platform built as a **Modular Monolith** (Spring Boot 3.5.7 + Java 21 + MySQL) with an independent **React + Vite + Tailwind CSS** frontend supporting `ADMIN`, `STUDENT`, and `COMPANY` dashboards.

## Project Structure

- `backend/` — Spring Boot REST API (`com.placement`)
- `frontend/` — React + Vite + Tailwind CSS web client
- `database/` — Reference MySQL 8 schema (`schema.sql`) and DB notes
- `docs/` — Architecture, API, and database design documentation

## Implemented Backend Modules (`com.placement`)

- **Phase 1 — `auth` / `security`**: Stateless JWT access & rotating refresh token authentication with BCrypt and role-based access (`ADMIN`, `STUDENT`, `COMPANY`)
- **Phase 2 — `student`**: Student profile, academics, skills, certifications, completion %, and admin verification
- **Phase 3 — `company`**: Company profiles, recruiter contacts, and admin verification
- **Phase 4 — `placement`**: Placement drives, eligibility criteria evaluation, open drive browsing, and lifecycle status management
- **Phase 5 — `resume`**: Versioned private PDF resume storage and download with content validation
- **Phase 6 — `application`**: Eligibility-gated drive applications, status progression, and withdrawals
- **Phase 7 — `interview`**: Interview scheduling, conflict prevention, completion/cancellation, and confidential evaluation feedback
- **Phase 8 — `offer`**: Draft/release/expiry/acceptance offer lifecycle, private offer letters, and multiple-offer policy enforcement
- **Phase 9 — `notification`**: Transaction-aware (`AFTER_COMMIT`) in-app notifications, admin announcements, and optional async SMTP email alerts
- **Phase 10 — `dashboard`**: Role-scoped Admin, Student, and Company dashboards (`/api/v1/dashboard/*`) and Admin placement analytics (`/api/v1/analytics/*`)
- **Phase 11 — `attendance`**: Applicant placement drive attendance tracking (`/api/v1/attendance/*`), bulk marking, drive/student summaries, and student history

## Environment Variables

Copy `.env.example` to `.env` in the repository root (or export the variables directly) before starting the backend:

```bash
cp .env.example .env
```

Required variables:
- `DB_URL` (`jdbc:mysql://localhost:3306/placement_management`)
- `DB_USERNAME` (`root`)
- `DB_PASSWORD` (your MySQL password)
- `JWT_SECRET` (Base64-encoded 256-bit+ key, e.g. `openssl rand -base64 64`)

## Running Locally

### Backend
```bash
cd backend
mvn clean test
mvn spring-boot:run
```
Swagger UI: `http://localhost:8080/swagger-ui.html`

### Frontend
```bash
cd frontend
npm install
npm run dev
```
App URL: `http://localhost:5173`
