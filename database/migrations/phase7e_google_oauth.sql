-- =============================================================================
-- Phase 7E Google OAuth Forward Migration Script
-- Target Database : placement_management (MySQL 8.x)
-- Scope           :
--   1. Idempotently add nullable users.google_subject_id VARCHAR(255) NULL
--   2. Idempotently add unique index uk_users_google_subject on users(google_subject_id)
--   3. Idempotently create oauth_handoff_codes table with SHA-256 hash uniqueness
--      and user foreign key.
--
-- IMPORTANT:
--   * Stop the application and take a mysqldump backup before running in production.
--   * Does NOT modify existing user rows or password nullability.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_phase7e_apply_google_oauth;

DELIMITER $$

CREATE PROCEDURE sp_phase7e_apply_google_oauth()
BEGIN
    DECLARE v_col_exists INT DEFAULT 0;
    DECLARE v_idx_exists INT DEFAULT 0;

    SELECT COUNT(*) INTO v_col_exists
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'google_subject_id';

    IF v_col_exists = 0 THEN
        ALTER TABLE users
            ADD COLUMN google_subject_id VARCHAR(255) NULL AFTER email;
        SELECT 'Added users.google_subject_id column' AS migration_status;
    ELSE
        SELECT 'Column users.google_subject_id already exists' AS migration_status;
    END IF;

    SELECT COUNT(*) INTO v_idx_exists
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND INDEX_NAME = 'uk_users_google_subject';

    IF v_idx_exists = 0 THEN
        ALTER TABLE users
            ADD UNIQUE KEY uk_users_google_subject (google_subject_id);
        SELECT 'Added unique index uk_users_google_subject on users' AS migration_status;
    ELSE
        SELECT 'Unique index uk_users_google_subject already exists on users' AS migration_status;
    END IF;
END$$

DELIMITER ;

CALL sp_phase7e_apply_google_oauth();
DROP PROCEDURE IF EXISTS sp_phase7e_apply_google_oauth;

CREATE TABLE IF NOT EXISTS oauth_handoff_codes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code_hash VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    expected_portal VARCHAR(20) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    consumed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_oauth_handoff_code_hash (code_hash),
    KEY idx_oauth_handoff_user_id (user_id),
    KEY idx_oauth_handoff_expires_at (expires_at),
    CONSTRAINT fk_oauth_handoff_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
