-- =============================================================================
-- Phase 2 Guarded Rollback Script (SUPER_ADMIN -> ADMIN)
-- Target Database : placement_management (MySQL 8.4)
--
-- IMPORTANT PREREQUISITES BEFORE EXECUTING:
--   1. Stop the Spring Boot backend completely (no port 8080 listener).
--   2. Revert application code to Phase 1 (UserRole.ADMIN) BEFORE starting backend.
--   3. Alternatively, restore the full pre-Phase 2 mysqldump backup:
--        mysql -h 127.0.0.1 -P 3306 -u root -p placement_management < placement_management_pre_phase2_backup.sql
--
-- SAFETY ABORT CONDITIONS:
--   * Aborts if any BRANCH_ADMIN accounts exist (resolve or remove them explicitly first).
--   * Aborts if users.id=2 does not match expected untouched SUPER_ADMIN state.
--   * Aborts if users.id=1 STUDENT baseline invariants are violated.
--   * Verifies ROW_COUNT() = 1 on UPDATE before narrowing users.role ENUM back.
-- =============================================================================

USE placement_management;

-- -----------------------------------------------------------------------------
-- 1. PRE-ROLLBACK GUARD
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_rollback_preflight;

DELIMITER $$

CREATE PROCEDURE sp_phase2_rollback_preflight()
BEGIN
    DECLARE v_role_col_type TEXT;
    DECLARE v_branch_admin_cnt INT DEFAULT 0;
    DECLARE v_super_cnt INT DEFAULT 0;
    DECLARE v_admin_cnt INT DEFAULT 0;
    DECLARE v_u2_role VARCHAR(30);
    DECLARE v_u2_inst VARCHAR(40);
    DECLARE v_u2_branch VARCHAR(30);
    DECLARE v_u2_enabled TINYINT UNSIGNED;
    DECLARE v_u2_verified TINYINT UNSIGNED;
    DECLARE v_u1_role VARCHAR(30);
    DECLARE v_u1_inst VARCHAR(40);
    DECLARE v_u1_branch VARCHAR(30);
    DECLARE v_u1_enabled TINYINT UNSIGNED;
    DECLARE v_u1_verified TINYINT UNSIGNED;

    SELECT COLUMN_TYPE INTO v_role_col_type
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'role';

    IF COALESCE(v_role_col_type, '') NOT IN (
        'enum(''ADMIN'',''COMPANY'',''STUDENT'')',
        'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')',
        'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')'
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.role ENUM definition; expected Phase 1 or known Phase 2 ENUM state';
    END IF;

    SELECT COUNT(*) INTO v_branch_admin_cnt FROM users WHERE role = 'BRANCH_ADMIN';
    IF v_branch_admin_cnt > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: BRANCH_ADMIN rows exist; archive or delete them before reverting users.role ENUM';
    END IF;

    SELECT role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u1_role, v_u1_inst, v_u1_branch, v_u1_enabled, v_u1_verified
    FROM users
    WHERE id = 1;

    IF COALESCE(v_u1_role, '') <> 'STUDENT'
       OR NOT (v_u1_inst <=> 'JECRC_FOUNDATION')
       OR NOT (v_u1_branch <=> 'IT')
       OR COALESCE(v_u1_enabled, 0) <> 1
       OR COALESCE(v_u1_verified, 255) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: users.id=1 does not match Phase 1 baseline';
    END IF;

    SELECT COUNT(*) INTO v_super_cnt FROM users WHERE role = 'SUPER_ADMIN';
    SELECT COUNT(*) INTO v_admin_cnt FROM users WHERE role = 'ADMIN';
    SELECT role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u2_role, v_u2_inst, v_u2_branch, v_u2_enabled, v_u2_verified
    FROM users
    WHERE id = 2;

    IF NOT (
        (v_u2_role = 'SUPER_ADMIN' AND v_super_cnt = 1 AND v_admin_cnt = 0)
        OR (v_u2_role = 'ADMIN' AND v_admin_cnt = 1 AND v_super_cnt = 0)
    )
    OR v_u2_inst IS NOT NULL
    OR v_u2_branch IS NOT NULL
    OR COALESCE(v_u2_enabled, 0) <> 1
    OR COALESCE(v_u2_verified, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: users.id=2 does not match expected SUPER_ADMIN rollback baseline';
    END IF;
END$$

DELIMITER ;

CALL sp_phase2_rollback_preflight();
DROP PROCEDURE IF EXISTS sp_phase2_rollback_preflight;

-- -----------------------------------------------------------------------------
-- 2. STEP A: WIDEN ENUM TEMPORARILY TO INCLUDE ADMIN
--    Validates exact existing users.role ENUM before performing any ALTER.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_rollback_widen_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase2_rollback_widen_enum()
BEGIN
    DECLARE v_rb_current_enum TEXT;

    SELECT COLUMN_TYPE INTO v_rb_current_enum
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'role';

    IF COALESCE(v_rb_current_enum, '') = 'enum(''ADMIN'',''COMPANY'',''STUDENT'')' THEN
        SELECT 'users.role already uses Phase 1 ENUM' AS rb_widen_status;
    ELSEIF COALESCE(v_rb_current_enum, '') = 'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')' THEN
        SELECT 'users.role already uses transient widened Phase 2 ENUM' AS rb_widen_status;
    ELSEIF COALESCE(v_rb_current_enum, '') = 'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')' THEN
        ALTER TABLE users
            MODIFY COLUMN role ENUM('ADMIN','SUPER_ADMIN','BRANCH_ADMIN','COMPANY','STUDENT') NOT NULL;
        SELECT 'Widened users.role ENUM to include ADMIN for rollback' AS rb_widen_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.role ENUM definition before widening ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase2_rollback_widen_enum();
DROP PROCEDURE IF EXISTS sp_phase2_rollback_widen_enum;

-- -----------------------------------------------------------------------------
-- 3. STEP B: GUARDED DATA REVERT (users.id=2: SUPER_ADMIN -> ADMIN)
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_rollback_data;

DELIMITER $$

CREATE PROCEDURE sp_phase2_rollback_data()
BEGIN
    DECLARE v_u2_role VARCHAR(30);
    DECLARE v_rows_reverted INT DEFAULT 0;
    DECLARE v_super_cnt INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    SELECT role INTO v_u2_role FROM users WHERE id = 2 FOR UPDATE;

    IF v_u2_role = 'ADMIN' THEN
        SET v_rows_reverted = 0;
    ELSE
        UPDATE users
        SET role = 'ADMIN'
        WHERE id = 2
          AND role = 'SUPER_ADMIN'
          AND institution IS NULL
          AND branch IS NULL
          AND CAST(enabled AS UNSIGNED) = 1
          AND CAST(email_verified AS UNSIGNED) = 1
        LIMIT 1;

        SET v_rows_reverted = ROW_COUNT();
        IF v_rows_reverted <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected row count when reverting users.id=2 to ADMIN';
        END IF;
    END IF;

    SELECT COUNT(*) INTO v_super_cnt FROM users WHERE role = 'SUPER_ADMIN';
    IF v_super_cnt <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: SUPER_ADMIN rows still exist';
    END IF;

    COMMIT;

    SELECT
        v_rows_reverted AS users_id2_rows_reverted,
        IF(v_rows_reverted = 0, 'ALREADY_REVERTED (NO-OP)', 'ROLLED_BACK') AS rollback_status;
END$$

DELIMITER ;

CALL sp_phase2_rollback_data();
DROP PROCEDURE IF EXISTS sp_phase2_rollback_data;

-- -----------------------------------------------------------------------------
-- 4. STEP C: RESTORE PHASE 1 ENUM
--    Fails hard via SIGNAL if SUPER_ADMIN / BRANCH_ADMIN rows remain or ENUM
--    state is unexpected.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase2_rollback_narrow_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase2_rollback_narrow_enum()
BEGIN
    DECLARE v_leftover_new_roles INT DEFAULT 0;
    DECLARE v_rb_enum_now TEXT;

    SELECT COUNT(*) INTO v_leftover_new_roles
    FROM users
    WHERE role IN ('SUPER_ADMIN', 'BRANCH_ADMIN');

    IF v_leftover_new_roles > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Cannot narrow users.role ENUM because SUPER_ADMIN or BRANCH_ADMIN rows still exist';
    END IF;

    SELECT COLUMN_TYPE INTO v_rb_enum_now
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'role';

    IF COALESCE(v_rb_enum_now, '') = 'enum(''ADMIN'',''COMPANY'',''STUDENT'')' THEN
        SELECT 'users.role already restored to Phase 1 ENUM' AS rb_narrow_status;
    ELSEIF COALESCE(v_rb_enum_now, '') IN (
        'enum(''ADMIN'',''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')',
        'enum(''SUPER_ADMIN'',''BRANCH_ADMIN'',''COMPANY'',''STUDENT'')'
    ) THEN
        ALTER TABLE users
            MODIFY COLUMN role ENUM('ADMIN','COMPANY','STUDENT') NOT NULL;
        SELECT 'Restored users.role ENUM to Phase 1 definition' AS rb_narrow_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.role ENUM definition before narrowing ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase2_rollback_narrow_enum();
DROP PROCEDURE IF EXISTS sp_phase2_rollback_narrow_enum;

-- -----------------------------------------------------------------------------
-- 5. POST-ROLLBACK VERIFICATION
-- -----------------------------------------------------------------------------
SHOW COLUMNS FROM users LIKE 'role';

SELECT
    id,
    role,
    institution,
    branch,
    CAST(enabled AS UNSIGNED) AS enabled_bit,
    CAST(email_verified AS UNSIGNED) AS email_verified_bit
FROM users
ORDER BY id;
