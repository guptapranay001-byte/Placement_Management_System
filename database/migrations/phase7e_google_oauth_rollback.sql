-- =============================================================================
-- Phase 7E Google OAuth Guarded Rollback Script
-- Target Database : placement_management (MySQL 8.x)
-- Scope           :
--   Safely rolls back Phase 7E schema changes ONLY when zero users have a
--   linked google_subject_id. Aborts with SIGNAL SQLSTATE '45000' otherwise.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_phase7e_rollback_google_oauth;

DELIMITER $$

CREATE PROCEDURE sp_phase7e_rollback_google_oauth()
BEGIN
    DECLARE v_col_exists INT DEFAULT 0;
    DECLARE v_idx_exists INT DEFAULT 0;
    DECLARE v_linked_count INT DEFAULT 0;

    SELECT COUNT(*) INTO v_col_exists
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'google_subject_id';

    IF v_col_exists > 0 THEN
        SELECT COUNT(*) INTO v_linked_count
        FROM users
        WHERE google_subject_id IS NOT NULL;

        IF v_linked_count > 0 THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'Cannot rollback Phase 7E: linked google_subject_id rows exist in users';
        END IF;
    END IF;

    DROP TABLE IF EXISTS oauth_handoff_codes;

    SELECT COUNT(*) INTO v_idx_exists
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND INDEX_NAME = 'uk_users_google_subject';

    IF v_idx_exists > 0 THEN
        ALTER TABLE users DROP INDEX uk_users_google_subject;
    END IF;

    IF v_col_exists > 0 THEN
        ALTER TABLE users DROP COLUMN google_subject_id;
    END IF;

    SELECT 'Rolled back Phase 7E Google OAuth schema cleanly' AS rollback_status;
END$$

DELIMITER ;

CALL sp_phase7e_rollback_google_oauth();
DROP PROCEDURE IF EXISTS sp_phase7e_rollback_google_oauth;
