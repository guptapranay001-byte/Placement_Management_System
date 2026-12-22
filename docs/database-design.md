# Database Design

## Module-to-Table Ownership (`placement_management`)

| Backend Module | Owned Tables | Purpose |
| :--- | :--- | :--- |
| `auth` | `users`, `refresh_tokens` | Credentials, `SUPER_ADMIN`/`BRANCH_ADMIN`/`STUDENT`/`COMPANY` roles, `institution`, email-derived/assigned `branch` (`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`), email OTP status, hashed refresh token sessions |
| `student` | `students`, `academic_records`, `student_skills`, `student_certifications` | Personal info, college/semester/CGPA/backlog tracking, 10th/12th/diploma records, skills, certifications, completion tracking |
| `company` | `companies` | Company profile (industry, size, location, contacts, logo), embedded recruiter contact details, and Admin verification workflow |
| `placement` | `placement_drives`, `placement_drive_eligible_branches`, `placement_drive_graduation_years`, `placement_drive_required_skills` | Recruitment opportunities for verified companies, CTC/stipend, CGPA/backlog/branch/year/skill eligibility criteria, application windows, and lifecycle status |
| `resume` | `resumes` | Versioned PDF resume metadata, randomized storage key/filename, file size, active version flag, and upload timestamps (PDF binaries stored outside public web roots) |
| `application` | `applications` *(Phase 6, PT-016)* | Drive applications (`APPLIED`, `UNDER_REVIEW`, `SHORTLISTED`, `REJECTED`, `SELECTED`, `WITHDRAWN`, `CANCELLED`), unique `(student_id, drive_id)` constraint, active resume link, reviewer remarks, rejection reason, and withdrawal timestamps |
| `offer` | `offers` *(Phase 8)* | Job offers linked uniquely per selected application, compensation breakdown, release/expiry/joining dates, private PDF offer-letter metadata (`offer_letter_storage_key`), status lifecycle, and acceptance timestamps |
| `attendance` | `attendance` *(Phase 11)* | Applicant placement drive attendance (`PRESENT`/`ABSENT`), unique `application_id` constraint, optional admin remarks, and authenticated `marked_by_user_id` audit trail |
| `interview` | `interviews` *(Phase 7)* | Interview rounds (`ONLINE`/`OFFLINE`), schedules, interviewer contact, status lifecycle, internal remarks, and embedded structured evaluation feedback |
| `notification` | `notifications`, `notification_announcements` *(Phase 9)* | Per-user event notifications (`APPLICATION_*`, `INTERVIEW_*`, `OFFER_*`, announcements) with per-recipient idempotency `(recipient_user_id, event_key)`, read/unread timestamps, navigation `action_url`, and admin announcement audit history |
| `dashboard` | *(read-only JPQL projections, Phase 10)* | Aggregates KPIs, funnels, CTC distributions, and monthly trends across `students`, `companies`, `placement_drives`, `applications`, `interviews`, `offers`, and `notifications` without duplicate tables |

---

## Schema Management & Migrations

- Default runtime configuration (`application.properties`) sets `spring.jpa.hibernate.ddl-auto=${JPA_DDL_AUTO:validate}`; `application-test.properties` retains `create-drop` strictly for isolated in-memory H2 tests.
- Flyway and Liquibase are intentionally not used. Schema and index updates are authored and reviewed as versioned SQL scripts in [`database/migrations/`](../database/migrations) rather than applied automatically by Hibernate (`ddl-auto=update`).
- See [`database/README.md`](../database/README.md) for script classifications (historical data-dependent Phase 1–3 scripts vs. reusable idempotent PT-014/PT-021 index migrations), fresh-database bootstrap steps, verification procedures, and the optional [`schema_migration_history.sql`](../database/schema_migration_history.sql) ledger pattern.
- Referential integrity uses restrictive foreign keys across placement history (`students`, `companies`, `placement_drives`, `applications`, `interviews`, `offers`, `attendance`), with `ON DELETE SET NULL` reserved for `applications.resume_id -> resumes(id)`.

---

## Phase 11 Attendance Table, Constraints & Relationships

- **`attendance`**:
  - `application_id` -> `applications.id` (`ManyToOne`, `NOT NULL`) with unique constraint `uk_attendance_application_id` ensuring at most one attendance record per drive application.
  - `Student` and `PlacementDrive` associations are derived through `Application` without duplicating `student_id` or `drive_id` columns.
  - `marked_by_user_id` -> `users.id` (`ManyToOne`, `NOT NULL`) tracks the authenticated Admin (`SUPER_ADMIN` / `BRANCH_ADMIN`) who created or corrected the record.
  - `attendance_status` (`PRESENT` / `ABSENT`), optional `remarks`, `created_at`, `updated_at`, and indexes `idx_attendance_status`, `idx_attendance_marked_by`, and `idx_attendance_created_at`.

---

## Phase 10 Dashboard & Analytics Query Strategy & Indexes

No new tables are created for Phase 10; `DashboardQueryRepository` and `AnalyticsQueryRepository` execute conditional `COUNT(CASE WHEN ...)`, `MAX`, `GROUP BY`, `YEAR()`/`MONTH()`, and paginated scalar queries directly against existing indexed columns:
- **`students`**: `idx_students_verification_status`, `idx_students_placement_status`, `idx_students_branch_grad`
- **`companies`**: `idx_companies_verification_status`
- **`placement_drives`**: `idx_drives_company_id`, `idx_drives_status_window`
- **`applications`**: `idx_applications_student_id`, `idx_applications_drive_id`, `idx_applications_status`, `idx_applications_applied_at`
- **`interviews`**: `idx_interviews_application_id`, `idx_interviews_status`, `idx_interviews_scheduled_at`
- **`offers`**: `uk_offers_application_id`, `idx_offers_status`, `idx_offers_ctc_lpa`, `idx_offers_release_date`, `idx_offers_expiry_date`, `idx_offers_status_expiry`
- **`notifications`**: `idx_notifications_recipient_user`, `idx_notifications_created_at`, `idx_notifications_recipient_read_created`

---

## Phase 9 Notification Tables & Relationships

- **`notification_announcements`**:
  - `created_by_user_id` -> `users.id` (`ManyToOne`, Admin author)
  - Stores broadcast metadata (`title`, `message`, `notification_type`, `target_roles`, optional `action_url`, resolved `recipient_count`, `created_at`).
- **`notifications`**:
  - `recipient_user_id` -> `users.id` (`ManyToOne`, restrictive FK — accounts are soft-disabled under PT-002) — each row belongs to exactly one recipient user.
  - `announcement_id` -> `notification_announcements.id` (`ManyToOne`, nullable, restrictive FK).
  - Unique constraint `uk_notifications_recipient_event_key (recipient_user_id, event_key)` permits multiple recipients for one event (`event_key`) while preventing duplicate delivery per recipient on retries.
  - Indexes on `recipient_user_id`, `is_read`, `created_at`, `notification_type`, composite `(recipient_user_id, is_read, created_at)`, and `announcement_id` keep inbox queries, unread counts, bulk mark-read, and bulk read-cleanup fast without N+1 queries.
