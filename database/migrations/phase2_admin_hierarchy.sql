-- =============================================================================
-- Phase 2 Migration Script (Admin Role Hierarchy: ADMIN -> SUPER_ADMIN / BRANCH_ADMIN)
-- Target Database : placement_management (MySQL 8.4)
-- Scope           : Pre-flight verification + widened ENUM transition + strict guarded
--                   migration of users.id=2 (ADMIN -> SUPER_ADMIN) + narrowed ENUM
--
-- IMPORTANT PREREQUISITES BEFORE EXECUTING AGAINST LIVE MYSQL:
--   1. Stop the running Spring Boot backend completely (confirm port 8080 free so
--      DevTools / ddl-auto=update cannot execute unexpected DDL during migration).
--   2. Create and verify a full mysqldump backup before running this script:
--        mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_phase2_backup.sql
-- =============================================================================

USE placement_management;

-- -----------------------------------------------------------------------------
-- 1. PRE-MIGRATION READ-ONLY INSPECTION
-- -----------------------------------------------------------------------------
SHOW CREATE TABLE users;
SHOW COLUMNS FROM users LIKE 'role';
SHOW INDEX FROM users WHERE Key_name = 'idx_users_role_branch';

SELECT role, COUNT(*) AS row_count
FROM users
GROUP BY role
ORDER BY role;

SELECT
    id,
    role,
    institution,
    branch,
    CAST(enabled AS UNSIGNED) AS enabled_bit,
    CAST(email_verified AS UNSIGNED) AS email_verified_bit,
    email_verified_at
FROM users
ORDER BY id;

-- -----------------------------------------------------------------------------
-- 2. PRE-FLIGHT SAFETY GUARD (Aborts before ANY DDL if baseline invariants fail)
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_preflight_guard;

DELIMITER $$

CREATE PROCEDURE sp_phase2_preflight_guard()
BEGIN
    DECLARE v_role_col_type TEXT;
    DECLARE v_u1_role VARCHAR(30);
    DECLARE v_u1_inst VARCHAR(40);
    DECLARE v_u1_branch VARCHAR(30);
    DECLARE v_u1_enabled TINYINT UNSIGNED;
    DECLARE v_u1_verified TINYINT UNSIGNED;
    DECLARE v_u2_role VARCHAR(30);
    DECLARE v_u2_inst VARCHAR(40);
    DECLARE v_u2_branch VARCHAR(30);
    DECLARE v_u2_enabled TINYINT UNSIGNED;
    DECLARE v_u2_verified TINYINT UNSIGNED;
    DECLARE v_admin_cnt INT DEFAULT 0;
    DECLARE v_super_cnt INT DEFAULT 0;
    DECLARE v_branch_admin_cnt INT DEFAULT 0;

    SELECT COLUMN_TYPE INTO v_role_col_type
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'role';

    IF COALESCE(v_role_col_type, '') NOT IN (
        'enum(''ADMIN'',''COMPANY'',''STUDENT'')',
        'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')',
        'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')'
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.role ENUM definition; expected Phase 1, transient, or final Phase 2 ENUM';
    END IF;

    -- Verify users.id=1 Phase 1 baseline invariant remains untouched
    SELECT role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u1_role, v_u1_inst, v_u1_branch, v_u1_enabled, v_u1_verified
    FROM users
    WHERE id = 1;

    IF COALESCE(v_u1_role, '') <> 'STUDENT'
       OR NOT (v_u1_inst <=> 'JECRC_FOUNDATION')
       OR NOT (v_u1_branch <=> 'IT')
       OR COALESCE(v_u1_enabled, 0) <> 1
       OR COALESCE(v_u1_verified, 255) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 does not match expected Phase 1 STUDENT baseline';
    END IF;

    -- Verify users.id=2 admin invariant (Phase 1, transient widened recovery, or final Phase 2)
    SELECT role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u2_role, v_u2_inst, v_u2_branch, v_u2_enabled, v_u2_verified
    FROM users
    WHERE id = 2;

    SELECT COUNT(*) INTO v_admin_cnt FROM users WHERE role = 'ADMIN';
    SELECT COUNT(*) INTO v_super_cnt FROM users WHERE role = 'SUPER_ADMIN';
    SELECT COUNT(*) INTO v_branch_admin_cnt FROM users WHERE role = 'BRANCH_ADMIN';

    IF v_u2_inst IS NOT NULL
       OR v_u2_branch IS NOT NULL
       OR COALESCE(v_u2_enabled, 0) <> 1
       OR COALESCE(v_u2_verified, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=2 metadata does not match expected Admin baseline';
    END IF;

    IF NOT (
        (
            v_role_col_type = 'enum(''ADMIN'',''COMPANY'',''STUDENT'')'
            AND v_u2_role = 'ADMIN'
            AND v_admin_cnt = 1
            AND v_super_cnt = 0
            AND v_branch_admin_cnt = 0
        )
        OR (
            v_role_col_type = 'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')'
            AND (
                (v_u2_role = 'ADMIN' AND v_admin_cnt = 1 AND v_super_cnt = 0 AND v_branch_admin_cnt = 0)
                OR (v_u2_role = 'SUPER_ADMIN' AND v_admin_cnt = 0 AND v_super_cnt = 1 AND v_branch_admin_cnt = 0)
            )
        )
        OR (
            v_role_col_type = 'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')'
            AND v_u2_role = 'SUPER_ADMIN'
            AND v_admin_cnt = 0
            AND v_super_cnt >= 1
        )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected ADMIN / SUPER_ADMIN / BRANCH_ADMIN distribution before Phase 2 migration';
    END IF;
END$$

DELIMITER ;

CALL sp_phase2_preflight_guard();
DROP PROCEDURE IF EXISTS sp_phase2_preflight_guard;

-- -----------------------------------------------------------------------------
-- 3. STEP A: IDEMPOTENT TRANSIENT ENUM WIDENING
--    Validates exact existing users.role ENUM before performing any ALTER.
--    Adds SUPER_ADMIN and BRANCH_ADMIN while keeping ADMIN temporarily valid for
--    zero-downtime guarded UPDATE conversion in Section 4.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_widen_role_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase2_widen_role_enum()
BEGIN
    DECLARE v_current_role_enum TEXT;

    SELECT COLUMN_TYPE INTO v_current_role_enum
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'role';

    IF COALESCE(v_current_role_enum, '') = 'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')' THEN
        SELECT 'users.role already uses final Phase 2 ENUM' AS ddl_widen_status;
    ELSEIF COALESCE(v_current_role_enum, '') = 'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')' THEN
        SELECT 'users.role already uses transient widened Phase 2 ENUM' AS ddl_widen_status;
    ELSEIF COALESCE(v_current_role_enum, '') = 'enum(''ADMIN'',''COMPANY'',''STUDENT'')' THEN
        ALTER TABLE users
            MODIFY COLUMN role ENUM('ADMIN','SUPER_ADMIN','BRANCH_ADMIN','COMPANY','STUDENT') NOT NULL;
        SELECT 'Widened users.role ENUM to transient Phase 2 definition' AS ddl_widen_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.role ENUM definition before widening ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase2_widen_role_enum();
DROP PROCEDURE IF EXISTS sp_phase2_widen_role_enum;

-- -----------------------------------------------------------------------------
-- 4. STEP B: GUARDED TRANSACTIONAL DATA MIGRATION (users.id=2: ADMIN -> SUPER_ADMIN)
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_migrate_admin_to_super_admin;

DELIMITER $$

CREATE PROCEDURE sp_phase2_migrate_admin_to_super_admin()
BEGIN
    DECLARE v_u2_role VARCHAR(30);
    DECLARE v_u2_inst VARCHAR(40);
    DECLARE v_u2_branch VARCHAR(30);
    DECLARE v_u2_enabled TINYINT UNSIGNED;
    DECLARE v_u2_verified TINYINT UNSIGNED;
    DECLARE v_admin_cnt INT DEFAULT 0;
    DECLARE v_rows_updated INT DEFAULT 0;
    DECLARE v_u1_role VARCHAR(30);
    DECLARE v_u1_inst VARCHAR(40);
    DECLARE v_u1_branch VARCHAR(30);
    DECLARE v_u1_verified TINYINT UNSIGNED;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    SELECT role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u2_role, v_u2_inst, v_u2_branch, v_u2_enabled, v_u2_verified
    FROM users
    WHERE id = 2
    FOR UPDATE;

    SELECT COUNT(*) INTO v_admin_cnt FROM users WHERE role = 'ADMIN' FOR UPDATE;

    IF v_u2_role = 'SUPER_ADMIN' AND v_admin_cnt = 0 THEN
        SET v_rows_updated = 0;
    ELSE
        IF COALESCE(v_u2_role, '') <> 'ADMIN'
           OR v_admin_cnt <> 1
           OR v_u2_inst IS NOT NULL
           OR v_u2_branch IS NOT NULL
           OR COALESCE(v_u2_enabled, 0) <> 1
           OR COALESCE(v_u2_verified, 0) <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Locked users.id=2 does not match single ADMIN baseline';
        END IF;

        UPDATE users
        SET role = 'SUPER_ADMIN'
        WHERE id = 2
          AND role = 'ADMIN'
          AND institution IS NULL
          AND branch IS NULL
          AND CAST(enabled AS UNSIGNED) = 1
          AND CAST(email_verified AS UNSIGNED) = 1
        LIMIT 1;

        SET v_rows_updated = ROW_COUNT();
        IF v_rows_updated <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected exactly 1 row updated for users.id=2 -> SUPER_ADMIN';
        END IF;
    END IF;

    -- Post-update transactional assertions
    SELECT COUNT(*) INTO v_admin_cnt FROM users WHERE role = 'ADMIN';
    IF v_admin_cnt <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Legacy ADMIN rows remain after conversion';
    END IF;

    SELECT role INTO v_u2_role FROM users WHERE id = 2;
    IF COALESCE(v_u2_role, '') <> 'SUPER_ADMIN' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=2 did not transition to SUPER_ADMIN';
    END IF;

    SELECT role, institution, branch, CAST(email_verified AS UNSIGNED)
    INTO v_u1_role, v_u1_inst, v_u1_branch, v_u1_verified
    FROM users
    WHERE id = 1;

    IF COALESCE(v_u1_role, '') <> 'STUDENT'
       OR NOT (v_u1_inst <=> 'JECRC_FOUNDATION')
       OR NOT (v_u1_branch <=> 'IT')
       OR COALESCE(v_u1_verified, 255) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 invariant changed unexpectedly';
    END IF;

    COMMIT;

    SELECT
        v_rows_updated AS users_id2_rows_updated,
        IF(v_rows_updated = 0, 'ALREADY_MIGRATED (NO-OP)', 'COMMITTED') AS migration_status;
END$$

DELIMITER ;

CALL sp_phase2_migrate_admin_to_super_admin();
DROP PROCEDURE IF EXISTS sp_phase2_migrate_admin_to_super_admin;

-- -----------------------------------------------------------------------------
-- 5. STEP C: TIGHTEN ENUM TO FINAL PHASE 2 TARGET ROLES
--    Fails hard via SIGNAL if any ADMIN rows remain or ENUM state is unexpected.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_narrow_role_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase2_narrow_role_enum()
BEGIN
    DECLARE v_remaining_admin_rows INT DEFAULT 0;
    DECLARE v_role_enum_after_data TEXT;

    SELECT COUNT(*) INTO v_remaining_admin_rows FROM users WHERE role = 'ADMIN';
    IF v_remaining_admin_rows > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Cannot narrow users.role ENUM because ADMIN rows still exist';
    END IF;

    SELECT COLUMN_TYPE INTO v_role_enum_after_data
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'role';

    IF COALESCE(v_role_enum_after_data, '') = 'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')' THEN
        SELECT 'users.role already narrowed cleanly' AS ddl_narrow_status;
    ELSEIF COALESCE(v_role_enum_after_data, '') = 'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')' THEN
        ALTER TABLE users
            MODIFY COLUMN role ENUM('SUPER_ADMIN','BRANCH_ADMIN','COMPANY','STUDENT') NOT NULL;
        SELECT 'Narrowed users.role ENUM to final Phase 2 definition' AS ddl_narrow_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.role ENUM definition before narrowing ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase2_narrow_role_enum();
DROP PROCEDURE IF EXISTS sp_phase2_narrow_role_enum;

-- -----------------------------------------------------------------------------
-- 6. POST-MIGRATION AUDIT QUERIES
-- -----------------------------------------------------------------------------
SHOW COLUMNS FROM users LIKE 'role';
SHOW INDEX FROM users WHERE Key_name = 'idx_users_role_branch';

SELECT
    id,
    role,
    institution,
    branch,
    CAST(enabled AS UNSIGNED) AS enabled_bit,
    CAST(email_verified AS UNSIGNED) AS email_verified_bit,
    email_verified_at
FROM users
ORDER BY id;

SELECT
    id,
    user_id,
    college_name,
    branch,
    graduation_year,
    verification_status,
    placement_status
FROM students
ORDER BY id;
