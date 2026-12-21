-- =============================================================================
-- Phase 7C / PT-021-04 Additive Index Migration Script
-- Target Database : placement_management (MySQL 8.x)
-- Scope           : Idempotently add evaluated high-benefit analytics & cohort
--                   indexes without dropping existing indexes, altering constraints,
--                   or modifying stored rows.
--
-- Evaluated & Approved:
--   1. students(graduation_year)       -> idx_students_graduation_year
--      Supports graduationYear-only analytics/student filters & GROUP BY when branch is absent.
--   2. offers(status, responded_at)    -> idx_offers_status_responded_at
--      Supports ACCEPTED-offer date-range filters across analytics & monthly placement trends.
--
-- Evaluated & Omitted (unwarranted write overhead without selective predicates):
--   - students(updated_at), placement_drives(updated_at), offers(updated_at)
--
-- IMPORTANT:
--   * Stop the application before manual production execution and take a backup first:
--       mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_pt021_backup.sql
--   * Zero destructive DROP INDEX statements are included.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_pt021_add_index_if_missing;

DELIMITER $$

CREATE PROCEDURE sp_pt021_add_index_if_missing(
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

CALL sp_pt021_add_index_if_missing('students', 'idx_students_graduation_year', '`graduation_year`');
CALL sp_pt021_add_index_if_missing('offers', 'idx_offers_status_responded_at', '`status`, `responded_at`');

DROP PROCEDURE IF EXISTS sp_pt021_add_index_if_missing;

-- Post-migration verification
SELECT
    TABLE_NAME,
    INDEX_NAME,
    GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX SEPARATOR ', ') AS indexed_columns
FROM INFORMATION_SCHEMA.STATISTICS
WHERE TABLE_SCHEMA = DATABASE()
  AND INDEX_NAME IN (
      'idx_students_graduation_year',
      'idx_offers_status_responded_at'
  )
GROUP BY TABLE_NAME, INDEX_NAME
ORDER BY TABLE_NAME, INDEX_NAME;
