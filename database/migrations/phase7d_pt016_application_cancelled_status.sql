-- =============================================================================
-- Phase 7D / PT-016 Forward-Only Migration: Add ApplicationStatus.CANCELLED
-- Target Database : placement_management (MySQL 8.x)
-- Scope           : Safely append 'CANCELLED' to applications.status ENUM
--                   without modifying, rewriting, or deleting existing rows.
--
-- Schema Compatibility Note:
--   Two pre-migration ENUM orderings are recognized:
--     1. Live Hibernate-generated alphabetical ordering:
--          ENUM('APPLIED','REJECTED','SELECTED','SHORTLISTED','UNDER_REVIEW','WITHDRAWN')
--     2. Fresh database/schema.sql workflow ordering:
--          ENUM('APPLIED','UNDER_REVIEW','SHORTLISTED','REJECTED','SELECTED','WITHDRAWN')
--   This script preserves the exact existing member order and appends 'CANCELLED'
--   at the end (metadata-only InnoDB ENUM extension on MySQL 8.x), and preserves
--   existing nullability and DEFAULT clause (no unintended default drift).
--
-- IMPORTANT PREREQUISITES:
--   1. Stop the Spring Boot backend before applying this migration.
--   2. Back up the database first and confirm the dump is non-empty:
--        mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_pt016_backup.sql
--   3. Do NOT start the updated backend (with ApplicationStatus.CANCELLED)
--      against an unmigrated schema.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_pt016_add_application_cancelled_status;

DELIMITER $$

CREATE PROCEDURE sp_pt016_add_application_cancelled_status()
BEGIN
    DECLARE v_data_type VARCHAR(64);
    DECLARE v_col_type TEXT;
    DECLARE v_is_nullable VARCHAR(3);
    DECLARE v_col_default TEXT;
    DECLARE v_char_len BIGINT;
    DECLARE v_null_clause VARCHAR(20);
    DECLARE v_default_clause VARCHAR(100);
    DECLARE v_target_enum TEXT;

    SELECT DATA_TYPE, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT, CHARACTER_MAXIMUM_LENGTH
      INTO v_data_type, v_col_type, v_is_nullable, v_col_default, v_char_len
      FROM INFORMATION_SCHEMA.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE()
       AND TABLE_NAME = 'applications'
       AND COLUMN_NAME = 'status';

    IF v_data_type IS NULL THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'ABORT PT-016: applications.status column not found in current schema';
    END IF;

    IF v_data_type = 'varchar' THEN
        IF COALESCE(v_char_len, 0) < 9 THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'ABORT PT-016: applications.status VARCHAR length is shorter than 9 characters';
        END IF;
        SELECT 'applications.status is VARCHAR with sufficient length; no ENUM change required' AS migration_status;
    ELSEIF v_data_type <> 'enum' THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'ABORT PT-016: Unexpected data type for applications.status';
    ELSEIF LOCATE('''CANCELLED''', v_col_type) > 0 THEN
        IF v_col_type IN (
            'enum(''APPLIED'',''REJECTED'',''SELECTED'',''SHORTLISTED'',''UNDER_REVIEW'',''WITHDRAWN'',''CANCELLED'')',
            'enum(''APPLIED'',''UNDER_REVIEW'',''SHORTLISTED'',''REJECTED'',''SELECTED'',''WITHDRAWN'',''CANCELLED'')'
        ) THEN
            SELECT 'applications.status ENUM already contains CANCELLED; no change applied' AS migration_status;
        ELSE
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'ABORT PT-016: applications.status contains CANCELLED with an unrecognized ENUM definition';
        END IF;
    ELSE
        IF v_col_type = 'enum(''APPLIED'',''REJECTED'',''SELECTED'',''SHORTLISTED'',''UNDER_REVIEW'',''WITHDRAWN'')' THEN
            SET v_target_enum = 'ENUM(''APPLIED'',''REJECTED'',''SELECTED'',''SHORTLISTED'',''UNDER_REVIEW'',''WITHDRAWN'',''CANCELLED'')';
        ELSEIF v_col_type = 'enum(''APPLIED'',''UNDER_REVIEW'',''SHORTLISTED'',''REJECTED'',''SELECTED'',''WITHDRAWN'')' THEN
            SET v_target_enum = 'ENUM(''APPLIED'',''UNDER_REVIEW'',''SHORTLISTED'',''REJECTED'',''SELECTED'',''WITHDRAWN'',''CANCELLED'')';
        ELSE
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'ABORT PT-016: Unrecognized applications.status ENUM definition; inspect schema before migrating';
        END IF;

        SET v_null_clause = IF(v_is_nullable = 'NO', 'NOT NULL', 'NULL');
        SET v_default_clause = IF(
            v_col_default IS NOT NULL,
            CONCAT(' DEFAULT ', QUOTE(v_col_default)),
            ''
        );

        SET @ddl = CONCAT(
            'ALTER TABLE `applications` MODIFY COLUMN `status` ',
            v_target_enum,
            ' ',
            v_null_clause,
            v_default_clause
        );
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;

        SELECT 'Appended CANCELLED to applications.status ENUM safely' AS migration_status;
    END IF;
END$$

DELIMITER ;

CALL sp_pt016_add_application_cancelled_status();
DROP PROCEDURE IF EXISTS sp_pt016_add_application_cancelled_status;

-- Post-migration read-only verification
SELECT
    TABLE_NAME,
    COLUMN_NAME,
    DATA_TYPE,
    COLUMN_TYPE,
    IS_NULLABLE,
    COLUMN_DEFAULT
FROM INFORMATION_SCHEMA.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'applications'
  AND COLUMN_NAME = 'status';

SELECT status, COUNT(*) AS application_count
FROM applications
GROUP BY status
ORDER BY status;
