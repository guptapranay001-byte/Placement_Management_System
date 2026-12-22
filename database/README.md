# Database Setup (`placement_management`)

## Prerequisites
- MySQL `8.x` running locally on port `3306`
- Existing schema named `placement_management`

## Configuration
Credentials are supplied via environment variables (or a gitignored `.env` file) rather than committed in source files:
- `DB_URL` (default: `jdbc:mysql://localhost:3306/placement_management`)
- `DB_USERNAME` (default: `root`)
- `DB_PASSWORD` (your MySQL password)

## Hibernate & Versioned SQL Migrations
- Spring Boot defaults to `spring.jpa.hibernate.ddl-auto=${JPA_DDL_AUTO:validate}` so production startups validate JPA mappings against the schema without modifying tables automatically.
- The `test` profile (`application-test.properties`) retains `spring.jpa.hibernate.ddl-auto=create-drop` strictly for isolated in-memory H2 tests.
- All schema, foreign-key, enum, and index changes are managed manually through reviewed, versioned SQL scripts under [`migrations/`](./migrations) after taking a `mysqldump` backup—never rely on Hibernate `ddl-auto=update`.
- **No Flyway / Liquibase**: Migration tooling is intentionally kept manual SQL for this project (`ddl-auto=validate` + optional [`schema_migration_history.sql`](./schema_migration_history.sql)).

## Script Classification

| Script | Classification | Fresh DB | Existing DB | Notes |
| :--- | :--- | :--- | :--- | :--- |
| [`schema.sql`](./schema.sql) | Reference baseline DDL (`CREATE TABLE IF NOT EXISTS`) | **Safe (Required)** | Read-only reference / do not assume it alters existing columns | Already includes current enums, PT-002 restrictive FKs, PT-014 (10 indexes), and PT-021 (2 indexes). |
| [`schema_migration_history.sql`](./schema_migration_history.sql) | Optional manual migration ledger (`CREATE TABLE IF NOT EXISTS`) | Optional / Safe | Optional / Safe | Records `version`, `description`, `script_name`, `applied_at`, and `applied_by` without touching domain tables. |
| [`migrations/phase1_branch_reconciliation.sql`](./migrations/phase1_branch_reconciliation.sql) | **Historical, data-dependent reconciliation** | **DO NOT RUN** | **DO NOT blindly rerun** | Expects legacy `users.role='ADMIN'`, legacy `AI` branch enum, and historical baseline rows (`users.id=1/2`, `students.id=1`). |
| [`migrations/phase2_admin_hierarchy.sql`](./migrations/phase2_admin_hierarchy.sql) | **Historical, data-dependent reconciliation** | **DO NOT RUN** | **DO NOT blindly rerun** | Converts legacy `ADMIN` -> `SUPER_ADMIN` with strict guards on `users.id=1/2`. |
| [`migrations/phase2_admin_hierarchy_rollback.sql`](./migrations/phase2_admin_hierarchy_rollback.sql) | **Historical rollback** | **DO NOT RUN** | Emergency only | Reverts Phase 2 only when zero `BRANCH_ADMIN` rows exist and pre-Phase-2 invariants hold. |
| [`migrations/phase3_branch_ai_to_aids.sql`](./migrations/phase3_branch_ai_to_aids.sql) | **Historical, data-dependent reconciliation** | **DO NOT RUN** | **DO NOT blindly rerun** | Replaces legacy `AI` with `AIDS` and reassigns `users.id=7` (`tpo.aids@jecrc.ac.in`) with guards on `users.id=1/2/7` and `students.id=1`. |
| [`migrations/phase3_branch_ai_to_aids_rollback.sql`](./migrations/phase3_branch_ai_to_aids_rollback.sql) | **Historical rollback** | **DO NOT RUN** | Emergency only | Reverts Phase 3 only when no new `AIDS` user/student/drive rows exist. |
| [`migrations/phase7b_pt014_indexes.sql`](./migrations/phase7b_pt014_indexes.sql) | **Reusable, idempotent additive index migration** | Redundant (safe no-op) | **Safe to rerun** | Checks `INFORMATION_SCHEMA.STATISTICS` before creating each of the 10 approved indexes; zero `DROP INDEX` statements. |
| [`migrations/phase7b_pt014_indexes_rollback.sql`](./migrations/phase7b_pt014_indexes_rollback.sql) | Additive index rollback | N/A | Safe if rollback needed | Drops only the 10 indexes added by `phase7b_pt014_indexes.sql` if present. |
| [`migrations/phase7c_pt021_indexes.sql`](./migrations/phase7c_pt021_indexes.sql) | **Reusable, idempotent additive index migration** | Redundant (safe no-op) | **Safe to rerun** | Checks `INFORMATION_SCHEMA.STATISTICS` before creating `idx_students_graduation_year` and `idx_offers_status_responded_at`. |
| [`migrations/phase7c_pt021_indexes_rollback.sql`](./migrations/phase7c_pt021_indexes_rollback.sql) | Additive index rollback | N/A | Safe if rollback needed | Drops only the 2 indexes added by `phase7c_pt021_indexes.sql` if present. |
| [`migrations/phase7d_pt016_application_cancelled_status.sql`](./migrations/phase7d_pt016_application_cancelled_status.sql) | **Forward-only, idempotent ENUM extension** | Redundant (safe no-op) | **Required before deploying PT-016 backend** | Recognizes both Hibernate alphabetical ordering and `schema.sql` workflow ordering; appends `'CANCELLED'` preserving exact order, nullability, and default clause without modifying rows. |
| [`migrations/phase7d_pt016_application_cancelled_status_rollback.sql`](./migrations/phase7d_pt016_application_cancelled_status_rollback.sql) | **Guarded rollback (not reversible after use)** | N/A | Safe **only while zero `CANCELLED` rows exist** | Aborts with `SIGNAL SQLSTATE '45000'` if any row has `status = 'CANCELLED'`. Once used, retain `'CANCELLED'` or restore backup. |
| [`migrations/phase7e_google_oauth.sql`](./migrations/phase7e_google_oauth.sql) | **Forward-only, idempotent Google OAuth schema** | Redundant (safe no-op) | **Required before deploying Phase 7E backend** | Adds nullable unique `users.google_subject_id` (`uk_users_google_subject`) and creates `oauth_handoff_codes` without modifying existing rows. |
| [`migrations/phase7e_google_oauth_rollback.sql`](./migrations/phase7e_google_oauth_rollback.sql) | **Guarded rollback (not reversible after OAuth linking)** | N/A | Safe **only while zero `google_subject_id` values are linked** | Aborts with `SIGNAL SQLSTATE '45000'` if any `users.google_subject_id IS NOT NULL`; otherwise drops `oauth_handoff_codes`, `uk_users_google_subject`, and `google_subject_id`. |

## Fresh-Database Bootstrap Sequence
1. Ensure MySQL `8.x` is running and create the database (or let `schema.sql` create it):
   ```sql
   CREATE DATABASE IF NOT EXISTS placement_management
     CHARACTER SET utf8mb4
     COLLATE utf8mb4_0900_ai_ci;
   ```
2. Apply the baseline schema:
   ```bash
   mysql -h 127.0.0.1 -P 3306 -u root -p < database/schema.sql
   ```
   *(Do **not** execute historical Phase 1–3 reconciliation scripts on a fresh database.)*
3. *(Optional)* Create the migration history table and record the baseline row manually using [`schema_migration_history.sql`](./schema_migration_history.sql).
4. Configure `backend/.env` with `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `JWT_SECRET` (do not commit `.env`).
5. *(Optional, one-time)* Set `ADMIN_BOOTSTRAP_ENABLED=true` (plus bootstrap name/email/password) to create the initial `SUPER_ADMIN`, start the backend once, then reset `ADMIN_BOOTSTRAP_ENABLED=false`.
6. Start the backend using the default `spring.jpa.hibernate.ddl-auto=validate` setting (`mvn -f backend/pom.xml spring-boot:run`) and verify clean startup and `GET /api/v1/health`.

## Existing-Database Migration & Verification Procedure
1. **Stop the backend** so no running process holds pooled connections or stale schema metadata.
2. **Back up the database** and confirm the dump file is non-empty:
   ```bash
   mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_migration_backup.sql
   ```
3. **Verify script classification** in the table above. Never blindly rerun historical Phase 1–3 reconciliation scripts against an existing database.
4. **Apply only required reusable/versioned scripts** manually (for example `phase7b_pt014_indexes.sql`, `phase7c_pt021_indexes.sql`, `phase7d_pt016_application_cancelled_status.sql` before `PT-016`, and `phase7e_google_oauth.sql` before deploying the Phase 7E backend).
5. **Run read-only verification**:
   - Inspect the script's post-migration `INFORMATION_SCHEMA.STATISTICS` (or table/column) output.
   - Verify table/index expectations and confirm no unexpected row changes occurred.
   - *(Optional)* Insert a matching row into `schema_migration_history` using `INSERT IGNORE` (see commented examples in [`schema_migration_history.sql`](./schema_migration_history.sql)).
6. **Start the backend with default `ddl-auto=validate`** and verify Hibernate schema validation succeeds with zero errors, then check `GET /api/v1/health`.
