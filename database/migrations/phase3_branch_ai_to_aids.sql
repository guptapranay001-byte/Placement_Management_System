-- =============================================================================
-- Phase 3 Migration Script (Branch Correction: AI -> AIDS + TPO AIDS Assignment)
-- Target Database : placement_management (MySQL 8.4)
-- Scope           : Pre-flight verification + widened ENUM transition + guarded
--                   reassignment of users.id=7 (tpo.aids@jecrc.ac.in: IT -> AIDS)
--                   + active refresh token revocation for user_id=7 + narrowed ENUM
--
-- HISTORICAL NOTE:
--   Phase 1 and Phase 2 migration/rollback scripts are historical and untouched.
--
-- IMPORTANT PREREQUISITES BEFORE EXECUTING AGAINST LIVE MYSQL:
--   1. Stop the running Spring Boot backend completely (confirm port 8080 has no
--      active listener so DevTools / ddl-auto=update cannot execute unexpected DDL
--      or serve stale enum definitions).
--   2. Deploy / compile the updated backend (DepartmentBranch: AIDS replaces AI).
--   3. Create and verify a full mysqldump backup BEFORE executing this script:
--        mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_phase3_backup.sql
-- =============================================================================

USE placement_management;

-- -----------------------------------------------------------------------------
-- 1. PRE-MIGRATION READ-ONLY INSPECTION
-- -----------------------------------------------------------------------------
SHOW CREATE TABLE users;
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

SELECT
    id,
    user_id,
    college_name,
    branch,
    enrollment_number,
    verification_status,
    placement_status
FROM students
ORDER BY id;

SELECT
    (SELECT COUNT(*) FROM users WHERE branch = 'AI') AS users_with_ai_count,
    (SELECT COUNT(*) FROM students WHERE UPPER(TRIM(branch)) = 'AI') AS students_with_ai_count,
    (SELECT COUNT(*) FROM placement_drive_eligible_branches WHERE UPPER(TRIM(branch)) = 'AI') AS drive_branches_with_ai_count;

-- -----------------------------------------------------------------------------
-- 2. PRE-FLIGHT SAFETY GUARD (Aborts before ANY DDL if baseline invariants fail)
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_branch_preflight;

DELIMITER $$

CREATE PROCEDURE sp_phase3_branch_preflight()
BEGIN
    DECLARE v_branch_col_type TEXT;
    DECLARE v_branch_nullable VARCHAR(10);
    DECLARE v_idx_count INT DEFAULT 0;

    DECLARE v_users_ai_cnt INT DEFAULT 0;
    DECLARE v_students_ai_cnt INT DEFAULT 0;
    DECLARE v_drive_ai_cnt INT DEFAULT 0;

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

    SELECT COLUMN_TYPE, IS_NULLABLE
    INTO v_branch_col_type, v_branch_nullable
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch';

    IF COALESCE(v_branch_col_type, '') NOT IN (
        'enum(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')',
        'enum(''AI'',''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')',
        'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')'
    ) OR COALESCE(v_branch_nullable, '') <> 'YES' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.branch ENUM/nullability before Phase 3 migration';
    END IF;

    SELECT COUNT(*) INTO v_idx_count
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND INDEX_NAME = 'idx_users_role_branch';

    IF v_idx_count = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: idx_users_role_branch index missing on users';
    END IF;

    SELECT COUNT(*) INTO v_users_ai_cnt FROM users WHERE branch = 'AI';
    SELECT COUNT(*) INTO v_students_ai_cnt FROM students WHERE UPPER(TRIM(branch)) = 'AI';
    SELECT COUNT(*) INTO v_drive_ai_cnt FROM placement_drive_eligible_branches WHERE UPPER(TRIM(branch)) = 'AI';

    IF v_users_ai_cnt > 0 OR v_students_ai_cnt > 0 OR v_drive_ai_cnt > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Existing records use deprecated AI branch; classify them into CSAI/AIDS/CSE first';
    END IF;

    -- Verify Phase 1/2 student & super admin baselines remain untouched
    SELECT COUNT(*) INTO v_u1_cnt FROM users WHERE id = 1;
    IF v_u1_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record users.id=1 is missing';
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
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 STUDENT baseline invariant check failed';
    END IF;

    SELECT COUNT(*) INTO v_s1_cnt FROM students WHERE id = 1;
    IF v_s1_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record students.id=1 is missing';
    END IF;

    SELECT user_id, branch INTO v_s1_user_id, v_s1_branch
    FROM students
    WHERE id = 1;

    IF COALESCE(v_s1_user_id, 0) <> 1 OR COALESCE(v_s1_branch, '') <> 'IT' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: students.id=1 baseline invariant check failed';
    END IF;

    SELECT COUNT(*) INTO v_u2_cnt FROM users WHERE id = 2;
    IF v_u2_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record users.id=2 is missing';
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
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=2 SUPER_ADMIN baseline invariant check failed';
    END IF;

    -- Verify users.id=7 (tpo.aids@jecrc.ac.in) matches initial IT or already-migrated AIDS state
    SELECT COUNT(*) INTO v_u7_cnt FROM users WHERE id = 7;
    IF v_u7_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record users.id=7 is missing';
    END IF;

    SELECT LOWER(TRIM(email)), role, institution, branch, CAST(enabled AS UNSIGNED), CAST(email_verified AS UNSIGNED)
    INTO v_u7_email, v_u7_role, v_u7_inst, v_u7_branch, v_u7_enabled, v_u7_verified
    FROM users
    WHERE id = 7;

    IF COALESCE(v_u7_email, '') <> 'tpo.aids@jecrc.ac.in'
       OR COALESCE(v_u7_role, '') <> 'BRANCH_ADMIN'
       OR NOT (v_u7_inst <=> 'JECRC_FOUNDATION')
       OR COALESCE(v_u7_branch, '') NOT IN ('IT', 'AIDS')
       OR COALESCE(v_u7_enabled, 0) <> 1
       OR COALESCE(v_u7_verified, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=7 (tpo.aids@jecrc.ac.in) does not match expected Phase 3 baseline';
    END IF;

    IF v_branch_col_type = 'enum(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')'
       AND COALESCE(v_u7_branch, '') <> 'IT' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Initial ENUM state requires users.id=7 branch=IT';
    END IF;

    IF v_branch_col_type = 'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')'
       AND COALESCE(v_u7_branch, '') <> 'AIDS' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Final ENUM state requires users.id=7 branch=AIDS';
    END IF;
END$$

DELIMITER ;

CALL sp_phase3_branch_preflight();
DROP PROCEDURE IF EXISTS sp_phase3_branch_preflight;

-- -----------------------------------------------------------------------------
-- 3. STEP A: IDEMPOTENT TRANSIENT ENUM WIDENING
--    Adds AIDS alongside AI safely before data reassignment / narrowing.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_widen_branch_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase3_widen_branch_enum()
BEGIN
    DECLARE v_current_enum TEXT;

    SELECT COLUMN_TYPE INTO v_current_enum
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch';

    IF COALESCE(v_current_enum, '') = 'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        SELECT 'users.branch already uses final Phase 3 ENUM' AS ddl_widen_status;
    ELSEIF COALESCE(v_current_enum, '') = 'enum(''AI'',''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        SELECT 'users.branch already uses transient widened Phase 3 ENUM' AS ddl_widen_status;
    ELSEIF COALESCE(v_current_enum, '') = 'enum(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        ALTER TABLE users
            MODIFY COLUMN branch ENUM('AI','AIDS','CE','CSAI','CSE','ECE','EE','IT','ME') NULL AFTER institution;
        SELECT 'Widened users.branch ENUM to include AIDS' AS ddl_widen_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.branch ENUM before widening ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase3_widen_branch_enum();
DROP PROCEDURE IF EXISTS sp_phase3_widen_branch_enum;

-- -----------------------------------------------------------------------------
-- 4. STEP B: GUARDED TRANSACTIONAL REASSIGNMENT (users.id=7: IT -> AIDS)
--    Also revokes active refresh tokens for user_id=7 so no stale IT session persists.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_reassign_tpo_aids;

DELIMITER $$

CREATE PROCEDURE sp_phase3_reassign_tpo_aids()
BEGIN
    DECLARE v_u7_cnt INT DEFAULT 0;
    DECLARE v_u7_email VARCHAR(255);
    DECLARE v_u7_role VARCHAR(30);
    DECLARE v_u7_inst VARCHAR(40);
    DECLARE v_u7_branch VARCHAR(30);
    DECLARE v_rows_updated INT DEFAULT 0;
    DECLARE v_tokens_revoked INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    SELECT COUNT(*) INTO v_u7_cnt FROM users WHERE id = 7 FOR UPDATE;
    IF v_u7_cnt <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record users.id=7 is missing during reassignment';
    END IF;

    SELECT LOWER(TRIM(email)), role, institution, branch
    INTO v_u7_email, v_u7_role, v_u7_inst, v_u7_branch
    FROM users
    WHERE id = 7
    FOR UPDATE;

    IF COALESCE(v_u7_email, '') <> 'tpo.aids@jecrc.ac.in'
       OR COALESCE(v_u7_role, '') <> 'BRANCH_ADMIN'
       OR NOT (v_u7_inst <=> 'JECRC_FOUNDATION') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Locked users.id=7 metadata mismatch';
    END IF;

    IF v_u7_branch = 'AIDS' THEN
        SET v_rows_updated = 0;
        SET v_tokens_revoked = 0;
    ELSEIF v_u7_branch = 'IT' THEN
        UPDATE users
        SET branch = 'AIDS'
        WHERE id = 7
          AND LOWER(TRIM(email)) = 'tpo.aids@jecrc.ac.in'
          AND role = 'BRANCH_ADMIN'
          AND institution = 'JECRC_FOUNDATION'
          AND branch = 'IT'
        LIMIT 1;

        SET v_rows_updated = ROW_COUNT();
        IF v_rows_updated <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected exactly 1 row updated for users.id=7 -> AIDS';
        END IF;

        UPDATE refresh_tokens
        SET revoked = b'1'
        WHERE user_id = 7
          AND CAST(revoked AS UNSIGNED) = 0;
        SET v_tokens_revoked = ROW_COUNT();
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.id=7 branch value before reassignment';
    END IF;

    -- Confirm target branch updated and zero AI rows remain
    SELECT branch INTO v_u7_branch FROM users WHERE id = 7;
    IF COALESCE(v_u7_branch, '') <> 'AIDS' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=7 branch failed post-update assertion';
    END IF;

    COMMIT;

    SELECT
        v_rows_updated AS users_id7_rows_updated,
        v_tokens_revoked AS refresh_tokens_revoked,
        IF(v_rows_updated = 0, 'ALREADY_REASSIGNED (NO-OP)', 'COMMITTED') AS reassignment_status;
END$$

DELIMITER ;

CALL sp_phase3_reassign_tpo_aids();
DROP PROCEDURE IF EXISTS sp_phase3_reassign_tpo_aids;

-- -----------------------------------------------------------------------------
-- 5. STEP C: TIGHTEN ENUM TO FINAL 8 JECRC FOUNDATION BRANCHES (REMOVE AI)
--    Fails hard via SIGNAL if any AI rows exist or ENUM state is unexpected.
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase3_narrow_branch_enum;

DELIMITER $$

CREATE PROCEDURE sp_phase3_narrow_branch_enum()
BEGIN
    DECLARE v_remaining_ai_users INT DEFAULT 0;
    DECLARE v_branch_enum_after_data TEXT;

    SELECT COUNT(*) INTO v_remaining_ai_users FROM users WHERE branch = 'AI';
    IF v_remaining_ai_users > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Cannot narrow users.branch ENUM because AI rows still exist';
    END IF;

    SELECT COLUMN_TYPE INTO v_branch_enum_after_data
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch';

    IF COALESCE(v_branch_enum_after_data, '') = 'enum(''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        SELECT 'users.branch already narrowed to final Phase 3 ENUM' AS ddl_narrow_status;
    ELSEIF COALESCE(v_branch_enum_after_data, '') = 'enum(''AI'',''AIDS'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'')' THEN
        ALTER TABLE users
            MODIFY COLUMN branch ENUM('AIDS','CE','CSAI','CSE','ECE','EE','IT','ME') NULL AFTER institution;
        SELECT 'Narrowed users.branch ENUM (removed AI, retained AIDS)' AS ddl_narrow_status;
    ELSE
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected users.branch ENUM before narrowing ALTER';
    END IF;
END$$

DELIMITER ;

CALL sp_phase3_narrow_branch_enum();
DROP PROCEDURE IF EXISTS sp_phase3_narrow_branch_enum;

-- -----------------------------------------------------------------------------
-- 6. POST-MIGRATION VERIFICATION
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
