-- =============================================================================
-- Phase 3 Guarded Rollback Script (AIDS -> AI + users.id=7 -> IT)
-- Target Database : placement_management (MySQL 8.4)
--
-- IMPORTANT PREREQUISITES BEFORE EXECUTING:
--   1. Stop the Spring Boot backend completely (no port 8080 listener).
--   2. Revert application code to the pre-Phase-3 branch enum BEFORE starting backend.
--   3. Alternatively, restore the full pre-Phase 3 mysqldump backup:
--        mysql -h 127.0.0.1 -P 3306 -u root -p placement_management < placement_management_pre_phase3_backup.sql
--
-- SAFETY ABORT CONDITIONS:
--   * Aborts if any user OTHER than id=7 has branch='AIDS', or if any student/drive
--     record references branch='AIDS'.
--   * Aborts if users.id=1, students.id=1, or users.id=2 baseline invariants fail.
--   * Verifies ROW_COUNT() = 1 on UPDATE for users.id=7 before removing AIDS from ENUM.
-- =============================================================================

USE placement_management;

-- -----------------------------------------------------------------------------
-- 1. PRE-ROLLBACK GUARD
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_rollback_preflight;

DELIMITER $$

CREATE PROCEDURE sp_phase3_rollback_preflight()
BEGIN
    DECLARE v_branch_col_type TEXT;
    DECLARE v_other_aids_users INT DEFAULT 0;
    DECLARE v_students_aids_cnt INT DEFAULT 0;
    DECLARE v_drive_aids_cnt INT DEFAULT 0;

    DECLARE v_u1_cnt INT DEFAULT 0;
    DECLARE v_u1_role VARCHAR(30);
    DECLARE v_u1_inst VARCHAR(40);
    DECLARE v_u1_branch VARCHAR(30);
    DECLARE v_u1_enabled TINYINT UNSIGNED;
    DECLARE v_u1_verified TINYINT UNSIGNED;
    DECLARE v_s1_cnt INT DEFAULT 0;
    DECLARE v_s1_user_id BIGINT;
    DECLARE v_s1_branch VARCHAR(100);

    DECLARE v_u2_cnt INT DEFAULT 0;
    DECLARE v_u2_role VARCHAR(30);
    DECLARE v_u2_inst VARCHAR(40);
    DECLARE v_u2_branch VARCHAR(30);
    DECLARE v_u2_enabled TINYINT UNSIGNED;
    DECLARE v_u2_verified TINYINT UNSIGNED;

    DECLARE v_u7_cnt INT DEFAULT 0;
    DECLARE v_u7_email VARCHAR(255);
    DECLARE v_u7_role VARCHAR(30);
    DECLARE v_u7_inst VARCHAR(40);
    DECLARE v_u7_branch VARCHAR(30);
    DECLARE v_u7_enabled TINYINT UNSIGNED;
    DECLARE v_u7_verified TINYINT UNSIGNED;

    SELECT COLUMN_TYPE INTO v_branch_col_type
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch';

    IF COALESCE(v_branch_col_type, '') NOT IN (
        'enum(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')',
        'enum(''AI'',''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')',
        'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')'
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.branch ENUM definition';
    END IF;

    SELECT COUNT(*) INTO v_other_aids_users FROM users WHERE branch = 'AIDS' AND id <> 7;
    SELECT COUNT(*) INTO v_students_aids_cnt FROM students WHERE UPPER(TRIM(branch)) = 'AIDS';
    SELECT COUNT(*) INTO v_drive_aids_cnt FROM placement_drive_eligible_branches WHERE UPPER(TRIM(branch)) = 'AIDS';

    IF v_other_aids_users > 0 OR v_students_aids_cnt > 0 OR v_drive_aids_cnt > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: New AIDS student/admin/drive records exist; cannot revert ENUM safely';
    END IF;

    SELECT COUNT(*) INTO v_u1_cnt FROM users WHERE id = 1;
    IF v_u1_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Expected record users.id=1 is missing';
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
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: users.id=1 does not match expected baseline';
    END IF;

    SELECT COUNT(*) INTO v_s1_cnt FROM students WHERE id = 1;
    IF v_s1_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Expected record students.id=1 is missing';
    END IF;

    SELECT user_id, branch INTO v_s1_user_id, v_s1_branch
    FROM students
    WHERE id = 1;

    IF COALESCE(v_s1_user_id, 0) <> 1 OR COALESCE(v_s1_branch, '') <> 'IT' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: students.id=1 does not match user_id=1 and branch=IT baseline';
    END IF;

    SELECT COUNT(*) INTO v_u2_cnt FROM users WHERE id = 2;
    IF v_u2_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Expected record users.id=2 is missing';
    END IF;

    SELECT role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u2_role, v_u2_inst, v_u2_branch, v_u2_enabled, v_u2_verified
    FROM users
    WHERE id = 2;

    IF COALESCE(v_u2_role, '') <> 'SUPER_ADMIN'
       OR v_u2_inst IS NOT NULL
       OR v_u2_branch IS NOT NULL
       OR COALESCE(v_u2_enabled, 0) <> 1
       OR COALESCE(v_u2_verified, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: users.id=2 does not match expected SUPER_ADMIN baseline';
    END IF;

    SELECT COUNT(*) INTO v_u7_cnt FROM users WHERE id = 7;
    IF v_u7_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Expected record users.id=7 is missing';
    END IF;

    SELECT LOWER(TRIM(email)), role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u7_email, v_u7_role, v_u7_inst, v_u7_branch, v_u7_enabled, v_u7_verified
    FROM users
    WHERE id = 7;

    IF COALESCE(v_u7_email, '') <> 'tpo.aids@jecrc.ac.in'
       OR COALESCE(v_u7_role, '') <> 'BRANCH_ADMIN'
       OR NOT (v_u7_inst <=> 'JECRC_FOUNDATION')
       OR COALESCE(v_u7_branch, '') NOT IN ('AIDS', 'IT')
       OR COALESCE(v_u7_enabled, 0) <> 1
       OR COALESCE(v_u7_verified, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: users.id=7 does not match expected Phase 3 rollback baseline';
    END IF;
END$$

DELIMITER ;

CALL sp_phase3_rollback_preflight();
DROP PROCEDURE IF EXISTS sp_phase3_rollback_preflight;

-- -----------------------------------------------------------------------------
-- 2. STEP A: WIDEN ENUM TEMPORARILY TO INCLUDE AI
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_rollback_widen_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase3_rollback_widen_enum()
BEGIN
    DECLARE v_rb_current_enum TEXT;

    SELECT COLUMN_TYPE INTO v_rb_current_enum
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch';

    IF COALESCE(v_rb_current_enum, '') = 'enum(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        SELECT 'users.branch already uses pre-Phase-3 ENUM' AS rb_widen_status;
    ELSEIF COALESCE(v_rb_current_enum, '') = 'enum(''AI'',''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        SELECT 'users.branch already uses transient widened Phase 3 ENUM' AS rb_widen_status;
    ELSEIF COALESCE(v_rb_current_enum, '') = 'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        ALTER TABLE users
            MODIFY COLUMN branch ENUM('AI','AIDS','CE','CSAI','CSE','ECE','EE','IT','ME') NULL AFTER institution;
        SELECT 'Widened users.branch ENUM to include AI for rollback' AS rb_widen_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.branch ENUM before widening ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase3_rollback_widen_enum();
DROP PROCEDURE IF EXISTS sp_phase3_rollback_widen_enum;

-- -----------------------------------------------------------------------------
-- 3. STEP B: GUARDED DATA REVERT (users.id=7: AIDS -> IT)
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_rollback_data;

DELIMITER $$

CREATE PROCEDURE sp_phase3_rollback_data()
BEGIN
    DECLARE v_u7_cnt INT DEFAULT 0;
    DECLARE v_u7_branch VARCHAR(30);
    DECLARE v_rows_reverted INT DEFAULT 0;
    DECLARE v_tokens_revoked INT DEFAULT 0;
    DECLARE v_aids_cnt INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    SELECT COUNT(*) INTO v_u7_cnt FROM users WHERE id = 7 FOR UPDATE;
    IF v_u7_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Expected record users.id=7 is missing during data revert';
    END IF;

    SELECT branch INTO v_u7_branch FROM users WHERE id = 7 FOR UPDATE;

    IF v_u7_branch = 'IT' THEN
        SET v_rows_reverted = 0;
        SET v_tokens_revoked = 0;
    ELSEIF v_u7_branch = 'AIDS' THEN
        UPDATE users
        SET branch = 'IT'
        WHERE id = 7
          AND LOWER(TRIM(email)) = 'tpo.aids@jecrc.ac.in'
          AND role = 'BRANCH_ADMIN'
          AND institution = 'JECRC_FOUNDATION'
          AND branch = 'AIDS'
        LIMIT 1;

        SET v_rows_reverted = ROW_COUNT();
        IF v_rows_reverted <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Expected 1 row reverted for users.id=7';
        END IF;

        UPDATE refresh_tokens
        SET revoked = b'1'
        WHERE user_id = 7
          AND CAST(revoked AS UNSIGNED) = 0;
        SET v_tokens_revoked = ROW_COUNT();
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.id=7 branch value before revert';
    END IF;

    SELECT COUNT(*) INTO v_aids_cnt FROM users WHERE branch = 'AIDS';
    IF v_aids_cnt <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: AIDS rows still exist in users';
    END IF;

    COMMIT;

    SELECT
        v_rows_reverted AS users_id7_rows_reverted,
        v_tokens_revoked AS refresh_tokens_revoked,
        IF(v_rows_reverted = 0, 'ALREADY_REVERTED (NO-OP)', 'ROLLED_BACK') AS rollback_status;
END$$

DELIMITER ;

CALL sp_phase3_rollback_data();
DROP PROCEDURE IF EXISTS sp_phase3_rollback_data;

-- -----------------------------------------------------------------------------
-- 4. STEP C: RESTORE PRE-PHASE-3 ENUM
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_rollback_narrow_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase3_rollback_narrow_enum()
BEGIN
    DECLARE v_leftover_aids INT DEFAULT 0;
    DECLARE v_rb_enum_now TEXT;

    SELECT COUNT(*) INTO v_leftover_aids FROM users WHERE branch = 'AIDS';
    IF v_leftover_aids > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Cannot narrow users.branch ENUM while AIDS rows remain';
    END IF;

    SELECT COLUMN_TYPE INTO v_rb_enum_now
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch';

    IF COALESCE(v_rb_enum_now, '') = 'enum(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        SELECT 'users.branch already restored to pre-Phase-3 ENUM' AS rb_narrow_status;
    ELSEIF COALESCE(v_rb_enum_now, '') IN (
        'enum(''AI'',''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')',
        'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')'
    ) THEN
        ALTER TABLE users
            MODIFY COLUMN branch ENUM('AI','CE','CSAI','CSE','ECE','EE','IT','ME') NULL AFTER institution;
        SELECT 'Restored users.branch ENUM to pre-Phase-3 definition' AS rb_narrow_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT ROLLBACK: Unexpected users.branch ENUM before narrowing ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase3_rollback_narrow_enum();
DROP PROCEDURE IF EXISTS sp_phase3_rollback_narrow_enum;

-- -----------------------------------------------------------------------------
-- 5. POST-ROLLBACK VERIFICATION
-- -----------------------------------------------------------------------------
SHOW COLUMNS FROM users LIKE 'branch';
SHOW INDEX FROM users WHERE Key_name = 'idx_users_role_branch';

SELECT
    id,
    full_name,
    email,
    role,
    institution,
    branch,
    CAST(enabled AS UNSIGNED) AS enabled_bit,
    CAST(email_verified AS UNSIGNED) AS email_verified_bit
FROM users
ORDER BY id;
