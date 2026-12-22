-- =============================================================================
-- Phase 7D / PT-016 Guarded Rollback Script (Remove ApplicationStatus.CANCELLED)
-- Target Database : placement_management (MySQL 8.x)
--
-- WARNING — NOT REVERSIBLE ONCE 'CANCELLED' ROWS EXIST:
--   Removing 'CANCELLED' from applications.status ENUM is NOT safely reversible
--   if any application row has status = 'CANCELLED', because narrowing the ENUM
--   would fail in strict SQL mode or silently corrupt values in non-strict mode.
--   If any 'CANCELLED' rows exist, DO NOT execute a manual UPDATE to overwrite
--   them with REJECTED/WITHDRAWN; either retain 'CANCELLED' in the ENUM or
--   restore the pre-migration mysqldump backup explicitly.
--
-- PREREQUISITES:
--   1. Stop the Spring Boot backend completely.
--   2. Revert application code to a version without ApplicationStatus.CANCELLED
--      BEFORE restarting the backend after a rollback.
--   3. Confirm zero rows have status = 'CANCELLED'.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_pt016_rollback_application_cancelled_status;

DELIMITER $$

CREATE PROCEDURE sp_pt016_rollback_application_cancelled_status()
BEGIN
    DECLARE v_data_type VARCHAR(64);
    DECLARE v_col_type TEXT;
    DECLARE v_is_nullable VARCHAR(3);
    DECLARE v_col_default TEXT;
    DECLARE v_cancelled_cnt BIGINT DEFAULT 0;
    DECLARE v_null_clause VARCHAR(20);
    DECLARE v_default_clause VARCHAR(100);
    DECLARE v_target_enum TEXT;

    SELECT DATA_TYPE, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
      INTO v_data_type, v_col_type, v_is_nullable, v_col_default
      FROM INFORMATION_SCHEMA.COLUMNS
     WHERE TABLE_SCHEMA = DATABASE()
       AND TABLE_NAME = 'applications'
       AND COLUMN_NAME = 'status';

    IF v_data_type IS NULL THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'ABORT PT-016 ROLLBACK: applications.status column not found';
    END IF;

    IF v_data_type = 'varchar' THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'ABORT PT-016 ROLLBACK: applications.status is VARCHAR; no ENUM rollback applicable';
    END IF;

    SELECT COUNT(*) INTO v_cancelled_cnt
      FROM applications
     WHERE status = 'CANCELLED';

    IF v_cancelled_cnt > 0 THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'ABORT PT-016 ROLLBACK: Applications with status CANCELLED exist; rollback is not safely reversible without losing data. Retain CANCELLED or restore backup.';
    END IF;

    IF v_col_type IN (
        'enum(''APPLIED'',''REJECTED'',''SELECTED'',''SHORTLISTED'',''UNDER_REVIEW'',''WITHDRAWN'')',
        'enum(''APPLIED'',''UNDER_REVIEW'',''SHORTLISTED'',''REJECTED'',''SELECTED'',''WITHDRAWN'')'
    ) THEN
        SELECT 'applications.status ENUM already excludes CANCELLED; no rollback needed' AS rollback_status;
    ELSEIF v_col_type = 'enum(''APPLIED'',''REJECTED'',''SELECTED'',''SHORTLISTED'',''UNDER_REVIEW'',''WITHDRAWN'',''CANCELLED'')' THEN
        SET v_target_enum = 'ENUM(''APPLIED'',''REJECTED'',''SELECTED'',''SHORTLISTED'',''UNDER_REVIEW'',''WITHDRAWN'')';
    ELSEIF v_col_type = 'enum(''APPLIED'',''UNDER_REVIEW'',''SHORTLISTED'',''REJECTED'',''SELECTED'',''WITHDRAWN'',''CANCELLED'')' THEN
        SET v_target_enum = 'ENUM(''APPLIED'',''UNDER_REVIEW'',''SHORTLISTED'',''REJECTED'',''SELECTED'',''WITHDRAWN'')';
    ELSE
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'ABORT PT-016 ROLLBACK: Unrecognized applications.status ENUM definition';
    END IF;

    IF v_target_enum IS NOT NULL THEN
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

        SELECT 'Removed unused CANCELLED value from applications.status ENUM' AS rollback_status;
    END IF;
END$$

DELIMITER ;

CALL sp_pt016_rollback_application_cancelled_status();
DROP PROCEDURE IF EXISTS sp_pt016_rollback_application_cancelled_status;

-- Post-rollback verification
SELECT
    TABLE_NAME,
    COLUMN_NAME,
    COLUMN_TYPE,
    IS_NULLABLE,
    COLUMN_DEFAULT
FROM INFORMATION_SCHEMA.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'applications'
  AND COLUMN_NAME = 'status';
