-- =============================================================================
-- Phase 7B / PT-014 Rollback Script (Additive Indexes Only)
-- Target Database : placement_management (MySQL 8.x)
-- Scope           : Safely removes ONLY the indexes introduced by
--                   phase7b_pt014_indexes.sql if rollback is required.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_pt014_drop_index_if_exists;

DELIMITER $$

CREATE PROCEDURE sp_pt014_drop_index_if_exists(
    IN p_table_name VARCHAR(64),
    IN p_index_name VARCHAR(64)
)
BEGIN
    DECLARE v_exists INT DEFAULT 0;

    SELECT COUNT(*) INTO v_exists
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = p_table_name
      AND INDEX_NAME = p_index_name;

    IF v_exists > 0 THEN
        SET @ddl = CONCAT('ALTER TABLE `', p_table_name, '` DROP INDEX `', p_index_name, '`');
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
        SELECT CONCAT('Dropped index ', p_index_name, ' from ', p_table_name) AS rollback_status;
    ELSE
        SELECT CONCAT('Index ', p_index_name, ' not present on ', p_table_name) AS rollback_status;
    END IF;
END$$

DELIMITER ;

CALL sp_pt014_drop_index_if_exists('applications', 'idx_applications_resume_id');
CALL sp_pt014_drop_index_if_exists('applications', 'idx_applications_drive_status');
CALL sp_pt014_drop_index_if_exists('applications', 'idx_applications_student_applied_at');
CALL sp_pt014_drop_index_if_exists('refresh_tokens', 'idx_refresh_tokens_expiry_date');
CALL sp_pt014_drop_index_if_exists('placement_drives', 'idx_drives_status_closing');
CALL sp_pt014_drop_index_if_exists('placement_drive_eligible_branches', 'idx_drive_branches_branch_drive');
CALL sp_pt014_drop_index_if_exists('placement_drive_graduation_years', 'idx_drive_years_year_drive');
CALL sp_pt014_drop_index_if_exists('interviews', 'idx_interviews_app_round_status');
CALL sp_pt014_drop_index_if_exists('interviews', 'idx_interviews_status_scheduled_at');
CALL sp_pt014_drop_index_if_exists('users', 'idx_users_role_enabled_created');

DROP PROCEDURE IF EXISTS sp_pt014_drop_index_if_exists;
