-- =============================================================================
-- Phase 7B / PT-014 Additive Index Migration Script
-- Target Database : placement_management (MySQL 8.x)
-- Scope           : Idempotently add approved single and composite indexes
--                   without dropping existing indexes, altering constraints,
--                   or modifying stored rows.
--
-- IMPORTANT:
--   * Stop the application before manual production execution or verify against
--     a full mysqldump backup:
--       mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_pt014_backup.sql
--   * Zero destructive DROP INDEX statements are included.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_pt014_add_index_if_missing;

DELIMITER $$

CREATE PROCEDURE sp_pt014_add_index_if_missing(
    IN p_table_name VARCHAR(64),
    IN p_index_name VARCHAR(64),
    IN p_column_list VARCHAR(255)
)
BEGIN
    DECLARE v_exists INT DEFAULT 0;

    SELECT COUNT(*) INTO v_exists
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = p_table_name
      AND INDEX_NAME = p_index_name;

    IF v_exists = 0 THEN
        SET @ddl = CONCAT('ALTER TABLE `', p_table_name, '` ADD INDEX `', p_index_name, '` (', p_column_list, ')');
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
        SELECT CONCAT('Added index ', p_index_name, ' on ', p_table_name) AS migration_status;
    ELSE
        SELECT CONCAT('Index ', p_index_name, ' already exists on ', p_table_name) AS migration_status;
    END IF;
END$$

DELIMITER ;

CALL sp_pt014_add_index_if_missing('applications', 'idx_applications_resume_id', '`resume_id`');
CALL sp_pt014_add_index_if_missing('applications', 'idx_applications_drive_status', '`drive_id`, `status`');
CALL sp_pt014_add_index_if_missing('applications', 'idx_applications_student_applied_at', '`student_id`, `applied_at`');
CALL sp_pt014_add_index_if_missing('refresh_tokens', 'idx_refresh_tokens_expiry_date', '`expiry_date`');
CALL sp_pt014_add_index_if_missing('placement_drives', 'idx_drives_status_closing', '`status`, `application_closing_date`');
CALL sp_pt014_add_index_if_missing('placement_drive_eligible_branches', 'idx_drive_branches_branch_drive', '`branch`, `drive_id`');
CALL sp_pt014_add_index_if_missing('placement_drive_graduation_years', 'idx_drive_years_year_drive', '`graduation_year`, `drive_id`');
CALL sp_pt014_add_index_if_missing('interviews', 'idx_interviews_app_round_status', '`application_id`, `round_number`, `status`');
CALL sp_pt014_add_index_if_missing('interviews', 'idx_interviews_status_scheduled_at', '`status`, `scheduled_at`');
CALL sp_pt014_add_index_if_missing('users', 'idx_users_role_enabled_created', '`role`, `enabled`, `created_at`');

DROP PROCEDURE IF EXISTS sp_pt014_add_index_if_missing;

-- Post-migration verification
SELECT
    TABLE_NAME,
    INDEX_NAME,
    GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ', ') AS indexed_columns
FROM INFORMATION_SCHEMA.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND INDEX_NAME IN (
      'idx_applications_resume_id',
      'idx_applications_drive_status',
      'idx_applications_student_applied_at',
      'idx_refresh_tokens_expiry_date',
      'idx_drives_status_closing',
      'idx_drive_branches_branch_drive',
      'idx_drive_years_year_drive',
      'idx_interviews_app_round_status',
      'idx_interviews_status_scheduled_at',
      'idx_users_role_enabled_created'
  )
GROUP BY TABLE_NAME, INDEX_NAME
ORDER BY TABLE_NAME, INDEX_NAME;
