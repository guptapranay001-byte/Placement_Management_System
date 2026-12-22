-- =============================================================================
-- Optional Schema Migration History Pattern (PT-023)
-- Target Database : placement_management (MySQL 8.x)
-- Purpose         : Optional manual ledger for recording applied versioned SQL
--                   migrations without introducing Flyway or Liquibase.
-- Safety          : Idempotent DDL only (CREATE TABLE IF NOT EXISTS).
--                   Does NOT modify domain tables, existing rows, or runtime
--                   application behavior.
-- =============================================================================

USE placement_management;

CREATE TABLE IF NOT EXISTS schema_migration_history (
  version VARCHAR(100) NOT NULL,
  description VARCHAR(255) NOT NULL,
  script_name VARCHAR(255) NULL,
  applied_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  applied_by VARCHAR(120) NULL,
  PRIMARY KEY (version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- -----------------------------------------------------------------------------
-- Optional Usage Examples (commented out — execute manually ONLY after
-- verifying the corresponding migration or baseline script has been applied):
--
-- Fresh database baseline:
-- INSERT IGNORE INTO schema_migration_history (version, description, script_name, applied_by)
-- VALUES ('baseline-schema-v1', 'Fresh MySQL 8 baseline including PT-002, PT-014, and PT-021 definitions', 'database/schema.sql', CURRENT_USER());
--
-- Reusable additive index migrations (when applied to an existing pre-index DB):
-- INSERT IGNORE INTO schema_migration_history (version, description, script_name, applied_by)
-- VALUES ('phase7b-pt014-indexes', 'Additive FK and query performance indexes (10 indexes)', 'database/migrations/phase7b_pt014_indexes.sql', CURRENT_USER());
--
-- INSERT IGNORE INTO schema_migration_history (version, description, script_name, applied_by)
-- VALUES ('phase7c-pt021-indexes', 'Analytics cohort and accepted-offer responded_at indexes (2 indexes)', 'database/migrations/phase7c_pt021_indexes.sql', CURRENT_USER());
--
-- Audit applied migrations:
-- SELECT version, description, script_name, applied_at, applied_by
-- FROM schema_migration_history
-- ORDER BY applied_at ASC, version ASC;
-- -----------------------------------------------------------------------------
