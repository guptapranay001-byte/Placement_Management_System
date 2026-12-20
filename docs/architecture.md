# System Architecture

## Monorepo Layout
- `backend/`: Java 21 + Spring Boot 3.5.7 Modular Monolith REST API
- `frontend/`: React + Vite + JavaScript + Tailwind CSS Single-Page Application
- `database/`: MySQL 8 reference schema and setup documentation
- `docs/`: Architecture, API, and database design references

## Backend Modular Monolith (`com.placement`)
Each business feature is isolated in its own module package with `controller`, `service`, `repository`, `entity`, and `dto` layers where applicable:
- `auth`, `student`, `company`, `placement`, `application`, `attendance`, `resume`, `interview`, `notification`, `preparation`, `analytics`
- Shared infrastructure packages: `config`, `security`, `common/exception`, `common/response`, `common/util`

### Module Communication Rules
1. **Strict Repository Ownership**: A module never injects another module's JPA repository directly; cross-module interactions go through `@Service` boundaries.
2. **Synchronous Service Calls**: Used when immediate transactional checks are required (e.g., `application` validating eligibility via `student`, `placement`, and `resume`).
3. **In-Process Domain Events**: Workflow modules emit Spring application events consumed after commit (`@TransactionalEventListener(AFTER_COMMIT)`) by `notification` to avoid tight coupling or circular dependencies.

## Frontend ↔ Backend Integration
- Communicates solely via JSON REST APIs under `/api/v1/**`.
- Uses stateless JWT access tokens (`Authorization: Bearer <token>`) paired with DB-backed rotating refresh tokens (`/api/v1/auth/refresh`).
- Separate role-based portals (`ADMIN`, `STUDENT`, `COMPANY`) are enforced in both React routing and Spring Security method/filter rules.
