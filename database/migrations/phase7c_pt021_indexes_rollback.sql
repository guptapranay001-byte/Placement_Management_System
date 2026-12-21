-- =============================================================================
-- Phase 7C / PT-021-04 Rollback Script (Additive Indexes Only)
-- Target Database : placement_management (MySQL 8.x)
-- Scope           : Safely removes ONLY the indexes introduced by
--                   phase7c_pt021_indexes.sql if rollback is required.
-- =============================================================================

USE placement_management;

DROP PROCEDURE IF EXISTS sp_pt021_drop_index_if_exists;

DELIMITER $$

CREATE PROCEDURE sp_pt021_drop_index_if_exists(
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

CALL sp_pt021_drop_index_if_exists('students', 'idx_students_graduation_year');
CALL sp_pt021_drop_index_if_exists('offers', 'idx_offers_status_responded_at');

DROP PROCEDURE IF EXISTS sp_pt021_drop_index_if_exists;
