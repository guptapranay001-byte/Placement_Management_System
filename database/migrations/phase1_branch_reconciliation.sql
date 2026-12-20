-- =============================================================================
-- Phase 1 Migration & Reconciliation Script (JECRC Foundation Branch Identity)
-- Target Database : placement_management (MySQL 8.4)
-- Scope           : Pre-flight schema/data verification + strict atomic student/
--                   user reconciliation + post-migration audit
-- Option 1A Note  : Keeps users.role = 'ADMIN' untouched until Phase 2 cutover.
--
-- IMPORTANT PREREQUISITES BEFORE EXECUTING AGAINST LIVE MYSQL:
--   1. Stop the running Spring Boot backend (so DevTools / ddl-auto=update cannot
--      execute unexpected DDL or hold stale caches during migration).
--   2. Take a full mysqldump backup and confirm the backup file is non-empty:
--        mysqldump -h 127.0.0.1 -P 3306 -u root -p --single-transaction --routines --triggers placement_management > placement_management_pre_phase1_backup.sql
-- =============================================================================

USE placement_management;

-- -----------------------------------------------------------------------------
-- 1. PRE-MIGRATION READ-ONLY VERIFICATION (Run and inspect before Section 3)
-- -----------------------------------------------------------------------------
SHOW CREATE TABLE users;
SHOW COLUMNS FROM users LIKE 'branch';
SHOW INDEX FROM users WHERE Key_name = 'idx_users_role_branch';

SELECT
    id,
    role,
    institution,
    branch,
    SUBSTRING_INDEX(email, '@', -1) AS email_domain,
    (LOWER(email) REGEXP '^[a-z0-9_-]+(\\.[a-z0-9_-]+)*\\.it[0-9]{2}@jecrc\\.ac\\.in$') AS matches_it_foundation_email,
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
    enrollment_number,
    graduation_year,
    verification_status,
    placement_status
FROM students
ORDER BY id;

SELECT
    COUNT(*) AS admin_count,
    SUM(CASE WHEN CAST(enabled AS UNSIGNED) = 1 AND CAST(email_verified AS UNSIGNED) = 1 THEN 1 ELSE 0 END) AS ready_admin_count
FROM users
WHERE role = 'ADMIN';

-- -----------------------------------------------------------------------------
-- 2. IDEMPOTENT DDL GUARD (Preserves existing Hibernate-created ENUM & index)
--    On the live DB where Hibernate DevTools already added users.branch as
--    enum('AI','CE','CSAI','CSE','ECE','EE','IT','ME') and idx_users_role_branch,
--    these checks skip without modifying or reversing schema.
-- -----------------------------------------------------------------------------
SET @has_branch_col = (
    SELECT COUNT(*)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND COLUMN_NAME = 'branch'
);
SET @add_branch_sql = IF(
    @has_branch_col = 0,
    'ALTER TABLE users ADD COLUMN branch ENUM(''AI'',''CE'',''CSAI'',''CSE'',''ECE'',''EE'',''IT'',''ME'') NULL AFTER institution',
    'SELECT ''users.branch already exists — keeping existing schema'' AS ddl_status'
);
PREPARE stmt_add_branch FROM @add_branch_sql;
EXECUTE stmt_add_branch;
DEALLOCATE PREPARE stmt_add_branch;

SET @has_branch_idx = (
    SELECT COUNT(*)
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'users'
      AND INDEX_NAME = 'idx_users_role_branch'
);
SET @add_idx_sql = IF(
    @has_branch_idx = 0,
    'ALTER TABLE users ADD INDEX idx_users_role_branch (role, branch)',
    'SELECT ''idx_users_role_branch already exists — keeping existing index'' AS ddl_status'
);
PREPARE stmt_add_idx FROM @add_idx_sql;
EXECUTE stmt_add_idx;
DEALLOCATE PREPARE stmt_add_idx;

-- -----------------------------------------------------------------------------
-- 3. STRICT, IDEMPOTENT, TRANSACTIONAL DATA RECONCILIATION PROCEDURE
--    Safety Guarantees:
--      * Aborts with ROLLBACK (SQLSTATE 45000) if:
--          - users.branch ENUM does not accept 'IT' or users.institution rejects 'JECRC_FOUNDATION'
--          - users.id=1 is missing, duplicated by email, not STUDENT, not Foundation .itYY,
--            has email_verified != 0, or holds an unexpected institution/branch
--          - students.id=1 is missing, duplicated for user_id=1, mismatched user_id, wrong college_name,
--            wrong verification/placement status, or unexpected branch outside ('Information Technology', 'IT')
--          - users.id=2 (ADMIN) baseline count/status does not match Option 1A invariant
--      * Modifies ONLY users.id=1 and students.id=1 via primary-key WHERE guards + ROW_COUNT() assertions
--      * 100% idempotent: safe to rerun; second execution updates 0 rows cleanly
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS sp_phase1_branch_reconciliation;

DELIMITER $$

CREATE PROCEDURE sp_phase1_branch_reconciliation()
BEGIN
    DECLARE v_branch_col_type TEXT;
    DECLARE v_inst_col_type TEXT;
    DECLARE v_idx_count INT DEFAULT 0;

    DECLARE v_u1_count INT DEFAULT 0;
    DECLARE v_u1_dup_email_count INT DEFAULT 0;
    DECLARE v_u1_role VARCHAR(30);
    DECLARE v_u1_email VARCHAR(255);
    DECLARE v_u1_institution VARCHAR(60);
    DECLARE v_u1_branch VARCHAR(30);
    DECLARE v_u1_verified TINYINT UNSIGNED DEFAULT 0;
    DECLARE v_u1_enabled TINYINT UNSIGNED DEFAULT 0;

    DECLARE v_s_by_user_count INT DEFAULT 0;
    DECLARE v_s1_count INT DEFAULT 0;
    DECLARE v_extra_unreconciled_students INT DEFAULT 0;
    DECLARE v_s1_college VARCHAR(200);
    DECLARE v_s1_branch VARCHAR(100);
    DECLARE v_s1_ver_status VARCHAR(30);
    DECLARE v_s1_place_status VARCHAR(30);

    DECLARE v_admin_total INT DEFAULT 0;
    DECLARE v_u2_count INT DEFAULT 0;
    DECLARE v_u2_role VARCHAR(30);
    DECLARE v_u2_institution VARCHAR(60);
    DECLARE v_u2_branch VARCHAR(30);
    DECLARE v_u2_verified TINYINT UNSIGNED DEFAULT 0;
    DECLARE v_u2_enabled TINYINT UNSIGNED DEFAULT 0;

    DECLARE v_users_updated INT DEFAULT 0;
    DECLARE v_students_updated INT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    -- Check schema & ENUM compatibility before locking rows
    SELECT COLUMN_TYPE INTO v_branch_col_type
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND COLUMN_NAME = 'branch';

    SELECT COLUMN_TYPE INTO v_inst_col_type
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND COLUMN_NAME = 'institution';

    SELECT COUNT(*) INTO v_idx_count
    FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND INDEX_NAME = 'idx_users_role_branch';

    IF v_branch_col_type IS NULL OR (
        LOWER(v_branch_col_type) NOT LIKE 'varchar%'
        AND (
            v_branch_col_type NOT LIKE '%''IT''%'
            OR v_branch_col_type NOT LIKE '%''CSE''%'
            OR v_branch_col_type NOT LIKE '%''AI''%'
            OR v_branch_col_type NOT LIKE '%''ME''%'
            OR v_branch_col_type NOT LIKE '%''CE''%'
            OR v_branch_col_type NOT LIKE '%''ECE''%'
            OR v_branch_col_type NOT LIKE '%''CSAI''%'
            OR v_branch_col_type NOT LIKE '%''EE''%'
        )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.branch missing or ENUM definition incompatible with JECRC Foundation branch codes';
    END IF;

    IF v_inst_col_type IS NULL OR v_inst_col_type NOT LIKE '%''JECRC_FOUNDATION''%' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.institution missing or incompatible with JECRC_FOUNDATION';
    END IF;

    IF v_idx_count = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: idx_users_role_branch index missing on users';
    END IF;

    START TRANSACTION;

    -- Lock and validate users.id = 1
    SELECT COUNT(*) INTO v_u1_count
    FROM users
    WHERE id = 1
    FOR UPDATE;

    IF v_u1_count <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record users.id=1 is missing';
    END IF;

    SELECT
        role,
        email,
        institution,
        branch,
        CAST(email_verified AS UNSIGNED),
        CAST(enabled AS UNSIGNED)
    INTO
        v_u1_role,
        v_u1_email,
        v_u1_institution,
        v_u1_branch,
        v_u1_verified,
        v_u1_enabled
    FROM users
    WHERE id = 1
    FOR UPDATE;

    SELECT COUNT(*) INTO v_u1_dup_email_count
    FROM users
    WHERE LOWER(TRIM(email)) = LOWER(TRIM(v_u1_email));

    IF v_u1_dup_email_count <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Duplicate email detected for users.id=1';
    END IF;

    IF COALESCE(v_u1_role, '') <> 'STUDENT' OR COALESCE(v_u1_enabled, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 is not an enabled STUDENT record';
    END IF;

    IF NOT (COALESCE(LOWER(v_u1_email), '') REGEXP '^[a-z0-9_-]+(\\.[a-z0-9_-]+)*\\.it[0-9]{2}@jecrc\\.ac\\.in$') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 email does not match validated Foundation IT pattern (.itYY@jecrc.ac.in)';
    END IF;

    IF COALESCE(v_u1_verified, 255) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 email_verified is not expected baseline value 0';
    END IF;

    IF NOT (
        (v_u1_institution IS NULL AND v_u1_branch IS NULL)
        OR (v_u1_institution <=> 'JECRC_FOUNDATION' AND v_u1_branch <=> 'IT')
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=1 has unexpected institution or branch state';
    END IF;

    SELECT COUNT(*) INTO v_extra_unreconciled_students
    FROM users
    WHERE role = 'STUDENT'
      AND id <> 1
      AND (institution IS NULL OR branch IS NULL);

    IF v_extra_unreconciled_students > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected additional STUDENT rows exist without institution/branch assignment';
    END IF;

    -- Lock and validate students.id = 1 (and guard against duplicate user_id=1 rows)
    SELECT COUNT(*) INTO v_s_by_user_count
    FROM students
    WHERE user_id = 1
    FOR UPDATE;

    IF v_s_by_user_count <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected exactly 1 student profile row for user_id=1';
    END IF;

    SELECT COUNT(*) INTO v_s1_count
    FROM students
    WHERE id = 1 AND user_id = 1
    FOR UPDATE;

    IF v_s1_count <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected record students.id=1 linked to user_id=1 is missing';
    END IF;

    SELECT
        college_name,
        branch,
        verification_status,
        placement_status
    INTO
        v_s1_college,
        v_s1_branch,
        v_s1_ver_status,
        v_s1_place_status
    FROM students
    WHERE id = 1 AND user_id = 1
    FOR UPDATE;

    IF COALESCE(v_s1_college, '') <> 'JECRC Foundation'
       OR COALESCE(TRIM(v_s1_branch), '') NOT IN ('Information Technology', 'IT')
       OR COALESCE(v_s1_ver_status, '') <> 'VERIFIED'
       OR COALESCE(v_s1_place_status, '') <> 'PLACED' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: students.id=1 does not match expected baseline attributes';
    END IF;

    -- Lock and validate untouched Admin account (users.id = 2, Option 1A invariant)
    SELECT COUNT(*) INTO v_admin_total
    FROM users
    WHERE role = 'ADMIN'
    FOR UPDATE;

    SELECT COUNT(*) INTO v_u2_count
    FROM users
    WHERE id = 2
    FOR UPDATE;

    IF v_admin_total <> 1 OR v_u2_count <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Expected single ADMIN record at users.id=2 is missing or duplicated';
    END IF;

    SELECT
        role,
        institution,
        branch,
        CAST(email_verified AS UNSIGNED),
        CAST(enabled AS UNSIGNED)
    INTO
        v_u2_role,
        v_u2_institution,
        v_u2_branch,
        v_u2_verified,
        v_u2_enabled
    FROM users
    WHERE id = 2
    FOR UPDATE;

    IF COALESCE(v_u2_role, '') <> 'ADMIN' OR v_u2_institution IS NOT NULL OR v_u2_branch IS NOT NULL OR COALESCE(v_u2_verified, 0) <> 1 OR COALESCE(v_u2_enabled, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: users.id=2 ADMIN account does not match expected untouched baseline';
    END IF;

    -- Guarded UPDATE 1: ONLY users.id = 1 (no-op if already migrated)
    IF v_u1_institution IS NULL AND v_u1_branch IS NULL THEN
        UPDATE users
        SET
            institution = 'JECRC_FOUNDATION',
            branch = 'IT'
        WHERE id = 1
          AND role = 'STUDENT'
          AND institution IS NULL
          AND branch IS NULL
          AND LOWER(email) REGEXP '^[a-z0-9_-]+(\\.[a-z0-9_-]+)*\\.it[0-9]{2}@jecrc\\.ac\\.in$'
        LIMIT 1;

        SET v_users_updated = ROW_COUNT();
        IF v_users_updated <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected row count when updating users.id=1';
        END IF;
    END IF;

    -- Guarded UPDATE 2: ONLY students.id = 1 (no-op if already normalized)
    IF TRIM(v_s1_branch) = 'Information Technology' THEN
        UPDATE students
        SET branch = 'IT'
        WHERE id = 1
          AND user_id = 1
          AND TRIM(branch) = 'Information Technology'
        LIMIT 1;

        SET v_students_updated = ROW_COUNT();
        IF v_students_updated <> 1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Unexpected row count when updating students.id=1';
        END IF;
    END IF;

    -- Final post-update assertions inside transaction before COMMIT
    SELECT institution, branch, CAST(email_verified AS UNSIGNED)
    INTO v_u1_institution, v_u1_branch, v_u1_verified
    FROM users
    WHERE id = 1;

    SELECT branch, verification_status, placement_status
    INTO v_s1_branch, v_s1_ver_status, v_s1_place_status
    FROM students
    WHERE id = 1 AND user_id = 1;

    SELECT role, institution, branch, CAST(email_verified AS UNSIGNED)
    INTO v_u2_role, v_u2_institution, v_u2_branch, v_u2_verified
    FROM users
    WHERE id = 2;

    IF NOT (v_u1_institution <=> 'JECRC_FOUNDATION') OR NOT (v_u1_branch <=> 'IT') OR COALESCE(v_u1_verified, 255) <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Post-update invariant failed on users.id=1';
    END IF;

    IF NOT (COALESCE(v_s1_branch, '') COLLATE utf8mb4_bin = 'IT') OR COALESCE(v_s1_ver_status, '') <> 'VERIFIED' OR COALESCE(v_s1_place_status, '') <> 'PLACED' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Post-update invariant failed on students.id=1';
    END IF;

    IF COALESCE(v_u2_role, '') <> 'ADMIN' OR v_u2_institution IS NOT NULL OR v_u2_branch IS NOT NULL OR COALESCE(v_u2_verified, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ABORT: Post-update invariant failed on users.id=2 (ADMIN must remain untouched)';
    END IF;

    COMMIT;

    SELECT
        v_users_updated AS users_id1_rows_updated,
        v_students_updated AS students_id1_rows_updated,
        IF(v_users_updated = 0 AND v_students_updated = 0, 'ALREADY_RECONCILED (NO-OP)', 'COMMITTED') AS migration_status;
END$$

DELIMITER ;

CALL sp_phase1_branch_reconciliation();

DROP PROCEDURE IF EXISTS sp_phase1_branch_reconciliation;

-- -----------------------------------------------------------------------------
-- 4. POST-MIGRATION VERIFICATION QUERIES
-- -----------------------------------------------------------------------------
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
    s.id AS student_id,
    s.user_id,
    u.institution AS user_institution,
    u.branch AS user_branch,
    s.college_name,
    s.branch AS student_branch,
    s.graduation_year,
    s.verification_status,
    s.placement_status
FROM students s
JOIN users u ON u.id = s.user_id
ORDER BY s.id;

-- Expected: 0 rows returned
SELECT
    u.id AS user_id,
    u.institution,
    u.branch AS user_branch,
    s.id AS student_id,
    s.branch AS student_branch
FROM users u
LEFT JOIN students s ON s.user_id = u.id
WHERE u.role = 'STUDENT'
  AND (
      u.institution <> 'JECRC_FOUNDATION'
      OR u.institution IS NULL
      OR u.branch NOT IN ('IT', 'CSE', 'AI', 'ME', 'CE', 'ECE', 'CSAI', 'EE')
      OR u.branch IS NULL
      OR (s.id IS NOT NULL AND (s.branch COLLATE utf8mb4_bin) <> (u.branch COLLATE utf8mb4_bin))
  );

-- -----------------------------------------------------------------------------
-- 5. ROLLBACK REFERENCE (Data-only revert vs Schema revert)
-- -----------------------------------------------------------------------------
-- A) DATA-ONLY ROLLBACK (Recommended; keeps Hibernate-aligned users.branch & index):
--   START TRANSACTION;
--   UPDATE students SET branch = 'Information Technology' WHERE id = 1 AND user_id = 1 AND (branch COLLATE utf8mb4_bin) = 'IT' LIMIT 1;
--   UPDATE users SET institution = NULL, branch = NULL WHERE id = 1 AND role = 'STUDENT' LIMIT 1;
--   COMMIT;
--
-- B) FULL BACKUP RESTORE:
--   mysql -h 127.0.0.1 -P 3306 -u root -p placement_management < placement_management_pre_phase1_backup.sql
--
-- C) SCHEMA ROLLBACK (Only if reverting code to pre-Phase 1 AND backend is STOPPED / ddl-auto != update):
--   ALTER TABLE users DROP INDEX idx_users_role_branch, DROP COLUMN branch;
