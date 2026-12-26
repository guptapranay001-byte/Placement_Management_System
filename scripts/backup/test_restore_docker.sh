#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd -P)"
RESTORE_SCRIPT="${SCRIPT_DIR}/restore-docker.sh"

PASS_COUNT=0
FAIL_COUNT=0

TMP_ROOT="$(mktemp -d)"
cleanup() {
    rm -rf "$TMP_ROOT"
}
trap cleanup EXIT

assert_eq() {
    local expected="$1"
    local actual="$2"
    local label="$3"
    if [[ "$expected" == "$actual" ]]; then
        printf 'PASS: %s\n' "$label"
        PASS_COUNT=$((PASS_COUNT + 1))
    else
        printf 'FAIL: %s (expected=%s actual=%s)\n' "$label" "$expected" "$actual" >&2
        FAIL_COUNT=$((FAIL_COUNT + 1))
    fi
}

assert_nonzero() {
    local rc="$1"
    local label="$2"
    if [[ "$rc" -ne 0 ]]; then
        printf 'PASS: %s (exit=%d)\n' "$label" "$rc"
        PASS_COUNT=$((PASS_COUNT + 1))
    else
        printf 'FAIL: %s (expected non-zero exit)\n' "$label" >&2
        FAIL_COUNT=$((FAIL_COUNT + 1))
    fi
}

sha256_of() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | awk '{print $1}'
    else
        shasum -a 256 "$1" | awk '{print $1}'
    fi
}

# Prepare synthetic encrypted backup & mock identity
BDIR="${TMP_ROOT}/backups"
mkdir -p "$BDIR"
chmod 700 "$BDIR"
TS="20261226T020000Z"
AGE_NAME="placement_management_docker_${TS}.sql.gz.age"
AGE_PATH="${BDIR}/${AGE_NAME}"
SHA_PATH="${AGE_PATH}.sha256"
MAN_PATH="${BDIR}/placement_management_docker_${TS}.manifest.json"

PAYLOAD_GZ="${TMP_ROOT}/payload.sql.gz"
printf -- '-- Mock MySQL dump\nCREATE TABLE users (id BIGINT PRIMARY KEY);\nINSERT INTO users VALUES (1);\n' | gzip -9 > "$PAYLOAD_GZ"
cp "$PAYLOAD_GZ" "$AGE_PATH"
HASH="$(sha256_of "$AGE_PATH")"
printf '%s  %s\n' "$HASH" "$AGE_NAME" > "$SHA_PATH"
cat > "$MAN_PATH" <<EOF
{
  "script_version": "1.1.0",
  "backup_type": "mysql",
  "timestamp_utc": "${TS}",
  "database_name": "placement_management_docker",
  "backup_filename": "${AGE_NAME}",
  "sha256_checksum": "${HASH}",
  "encryption_format": "age"
}
EOF

ID_FILE="${TMP_ROOT}/identity.key"
printf 'AGE-SECRET-KEY-1MOCKTESTIDENTITYKEY0000000000000000000000000000000000\n' > "$ID_FILE"
chmod 600 "$ID_FILE"

ENV_FILE="${TMP_ROOT}/docker.env"
printf 'MYSQL_DATABASE=placement_management_docker\n' > "$ENV_FILE"

make_mock_age() {
    local bin_dir="$1"
    local mode="${2:-success}"
    mkdir -p "$bin_dir"
    cat > "${bin_dir}/age" <<EOF
#!/usr/bin/env bash
set -euo pipefail
MODE="${mode}"
[[ "\$MODE" == "decrypt_fail" ]] && { echo "age: mock decrypt error" >&2; exit 4; }
[[ "\$MODE" == "corrupt_gzip" ]] && { printf 'NOT-GZIP'; exit 0; }
[[ "\$MODE" == "empty_sql" ]] && { printf '' | gzip -9; exit 0; }
cat "\${4}"
EOF
    chmod +x "${bin_dir}/age"
}

make_mock_docker() {
    local bin_dir="$1"
    local mode="${2:-success}"
    local cmd_log="${3:-}"
    mkdir -p "$bin_dir"
    cat > "${bin_dir}/docker" <<EOF
#!/usr/bin/env bash
set -euo pipefail
MODE="${mode}"
CMD_LOG="${cmd_log}"
[[ -n "\$CMD_LOG" ]] && printf '%s\n' "\$*" >> "\$CMD_LOG"
if [[ "\$1" == "compose" ]]; then
    [[ "\$MODE" == "no_container" ]] && exit 0
    echo "mock-mysql-id"
    exit 0
fi
if [[ "\$1" == "inspect" ]]; then
    [[ "\$MODE" == "unhealthy" ]] && echo "true starting" || echo "true healthy"
    exit 0
fi
if [[ "\$1" == "exec" ]]; then
    if [[ "\$*" == *"printenv MYSQL_DATABASE"* ]]; then
        echo "placement_management_docker"
        exit 0
    fi
    if [[ "\$*" == *"information_schema.schemata"* ]]; then
        [[ "\$MODE" == "db_exists" ]] && echo "1" || echo "0"
        exit 0
    fi
    if [[ "\$*" == *"CREATE DATABASE"* ]]; then
        [[ "\$MODE" == "no_priv" ]] && { echo "ERROR 1044: Access denied" >&2; exit 1; }
        exit 0
    fi
    if [[ "\$MODE" == "restore_fail" ]]; then
        cat >/dev/null
        echo "ERROR 1064: mock SQL restore failure" >&2
        exit 1
    fi
    cat >/dev/null
    exit 0
fi
exit 1
EOF
    chmod +x "${bin_dir}/docker"
}

MOCK_OK="${TMP_ROOT}/bin_ok"
CMD_LOG="${TMP_ROOT}/docker_cmds.log"
make_mock_age "$MOCK_OK" "success"
make_mock_docker "$MOCK_OK" "success" "$CMD_LOG"

# 1. Verify-only mode succeeds without invoking docker or writing plaintext SQL on disk
OUT_VERIFY="$(PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" 2>&1)"
assert_eq "1" "$(printf '%s' "$OUT_VERIFY" | grep -q 'verify=PASSED restore=VERIFY_ONLY' && echo 1 || echo 0)" "verify-only mode passes"
assert_eq "0" "$([ -e "$CMD_LOG" ] && echo 1 || echo 0)" "verify-only mode does not call docker"
assert_eq "0" "$(find "$BDIR" -name '*.sql' -o -name '*.sql.gz' | wc -l | tr -d ' ')" "no plaintext SQL artifact on disk"
assert_eq "0" "$(printf '%s' "$OUT_VERIFY" | grep -E 'AGE-SECRET-KEY-|MYSQL_ROOT_PASSWORD|MYSQL_PASSWORD' >/dev/null && echo 1 || echo 0)" "no secret leakage in verify output"

# 2. Successful mock scratch-database restore
OUT_APPLY="$(PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --env-file "$ENV_FILE" --target-db "placetrack_restore_test_manual" --apply --confirm-restore "placetrack_restore_test_manual" 2>&1)"
assert_eq "1" "$(printf '%s' "$OUT_APPLY" | grep -q 'restore=SUCCESS' && echo 1 || echo 0)" "scratch database restore succeeds"
assert_eq "0" "$(grep -iE 'DROP DATABASE|DROP TABLE' "$CMD_LOG" >/dev/null && echo 1 || echo 0)" "no destructive DROP commands in host CLI"
assert_eq "0" "$(grep -E -- '(^|[[:space:]])-p[^[:space:]]|--password=|AGE-SECRET-KEY-' "$CMD_LOG" >/dev/null && echo 1 || echo 0)" "no passwords or private keys in host Docker CLI args"

# 3. Protected DBs & confirmation checks
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-db "placement_management" >/dev/null 2>&1
rc_host=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-db "placement_management_docker" >/dev/null 2>&1
rc_live=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-db "placetrack_restore_test_x" --apply --confirm-restore "wrong_name" >/dev/null 2>&1
rc_conf=$?
set -e
assert_nonzero "$rc_host" "refuses host database placement_management"
assert_nonzero "$rc_live" "refuses live Docker database placement_management_docker"
assert_nonzero "$rc_conf" "refuses mismatched --confirm-restore"

# 4. Identity & integrity failure cases
BAD_PERM_ID="${TMP_ROOT}/bad_perm.key"
cp "$ID_FILE" "$BAD_PERM_ID"
chmod 644 "$BAD_PERM_ID"
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "${BDIR}/missing.sql.gz.age" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_miss=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "${TMP_ROOT}/missing.key" >/dev/null 2>&1
rc_id_miss=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$BAD_PERM_ID" >/dev/null 2>&1
rc_id_perm=$?
set -e
assert_nonzero "$rc_miss" "fails on missing backup file"
assert_nonzero "$rc_id_miss" "fails on missing identity file"
assert_nonzero "$rc_id_perm" "fails on insecure identity file permissions (644)"

# Missing age binary
BIN_NO_AGE="${TMP_ROOT}/bin_no_age"
mkdir -p "$BIN_NO_AGE"
for tool in gzip python3 shasum sha256sum date awk wc mkdir chmod rm mv sed head tr find dirname basename pwd cat grep stat; do
    command -v "$tool" >/dev/null 2>&1 && ln -sf "$(command -v "$tool")" "${BIN_NO_AGE}/${tool}"
done
set +e
PATH="$BIN_NO_AGE" /bin/bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_no_age=$?
set -e
assert_nonzero "$rc_no_age" "fails cleanly when age CLI is missing"

# Corrupt gzip, empty SQL, decrypt fail
for amode in decrypt_fail corrupt_gzip empty_sql; do
    MOCK_A="${TMP_ROOT}/bin_${amode}"
    make_mock_age "$MOCK_A" "$amode"
    make_mock_docker "$MOCK_A" "success"
    set +e
    PATH="${MOCK_A}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" >/dev/null 2>&1
    rc_a=$?
    set -e
    assert_nonzero "$rc_a" "fails on $amode"
done

# Manifest mismatch & checksum mismatch
BDIR_BAD="${TMP_ROOT}/backups_bad"
mkdir -p "$BDIR_BAD"
cp "$AGE_PATH" "$SHA_PATH" "$BDIR_BAD/"
printf '{bad json' > "${BDIR_BAD}/placement_management_docker_${TS}.manifest.json"
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_BAD" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_man_inv=$?
printf '{"encryption_format":"age","backup_type":"wrong","backup_filename":"x","timestamp_utc":"x","sha256_checksum":"x"}\n' > "${BDIR_BAD}/placement_management_docker_${TS}.manifest.json"
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_BAD" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_man_mis=$?
cp "$MAN_PATH" "$BDIR_BAD/"
printf '0000000000000000000000000000000000000000000000000000000000000000  %s\n' "$AGE_NAME" > "${BDIR_BAD}/${AGE_NAME}.sha256"
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_BAD" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_sha_mis=$?
set -e
assert_nonzero "$rc_man_inv" "fails on invalid manifest JSON"
assert_nonzero "$rc_man_mis" "fails on manifest mismatch"
assert_nonzero "$rc_sha_mis" "fails on checksum mismatch"

# 5. Docker / MySQL failure modes in --apply mode
for dmode in db_exists no_container unhealthy no_priv restore_fail; do
    MOCK_D="${TMP_ROOT}/bin_${dmode}"
    make_mock_age "$MOCK_D" "success"
    make_mock_docker "$MOCK_D" "$dmode"
    set +e
    PATH="${MOCK_D}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --env-file "$ENV_FILE" --target-db "placetrack_restore_test_d" --apply --confirm-restore "placetrack_restore_test_d" >/dev/null 2>&1
    rc_d=$?
    set -e
    assert_nonzero "$rc_d" "fails cleanly on Docker/MySQL $dmode"
done

# 6. Shared lock collision & preservation
mkdir -p "${BDIR}/.placetrack-backup.lock"
printf '717171\n' > "${BDIR}/.placetrack-backup.lock/pid"
printf 'backup-all\n' > "${BDIR}/.placetrack-backup.lock/operation"
printf 'restore-lock-token\n' > "${BDIR}/.placetrack-backup.lock/token"
set +e
LOCK_ERR="$(PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" 2>&1)"
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "refuses restore while shared lock exists"
assert_eq "restore-lock-token" "$(cat "${BDIR}/.placetrack-backup.lock/token")" "preserves existing lock token"
rm -rf "${BDIR}/.placetrack-backup.lock"

# 7. Large SQL dump (>128 KB) passes without SIGPIPE & invalid non-empty SQL fails
BDIR_LARGE="${TMP_ROOT}/backups_large"
mkdir -p "$BDIR_LARGE"
chmod 700 "$BDIR_LARGE"
TS_LARGE="20261226T040000Z"
AGE_LARGE_NAME="placement_management_docker_${TS_LARGE}.sql.gz.age"
AGE_LARGE_PATH="${BDIR_LARGE}/${AGE_LARGE_NAME}"
python3 -c '
print("CREATE TABLE t (id INT PRIMARY KEY, payload VARCHAR(64));")
for i in range(1, 3501):
    print(f"INSERT INTO t VALUES ({i}, '\''placetrack-sigpipe-regression-padding-0123456789abcdef'\'');")
' | gzip -9 > "$AGE_LARGE_PATH"
LARGE_SHA="$(sha256_of "$AGE_LARGE_PATH")"
printf '%s  %s\n' "$LARGE_SHA" "$AGE_LARGE_NAME" > "${AGE_LARGE_PATH}.sha256"
printf '{"encryption_format":"age","backup_type":"mysql","backup_filename":"%s","timestamp_utc":"%s","sha256_checksum":"%s"}\n' \
    "$AGE_LARGE_NAME" "$TS_LARGE" "$LARGE_SHA" > "${BDIR_LARGE}/placement_management_docker_${TS_LARGE}.manifest.json"
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_LARGE" --backup-file "$AGE_LARGE_PATH" --age-identity "$ID_FILE" >/dev/null
assert_eq "0" "$?" "valid >128 KB SQL dump passes verification without SIGPIPE"

# Invalid non-empty SQL (no MySQL dump / CREATE TABLE / INSERT INTO markers) must fail
BDIR_INVSQL="${TMP_ROOT}/backups_invsql"
mkdir -p "$BDIR_INVSQL"
chmod 700 "$BDIR_INVSQL"
TS_INV="20261226T040500Z"
AGE_INV_NAME="placement_management_docker_${TS_INV}.sql.gz.age"
AGE_INV_PATH="${BDIR_INVSQL}/${AGE_INV_NAME}"
printf 'SELECT 1;\n' | gzip -9 > "$AGE_INV_PATH"
INV_SHA="$(sha256_of "$AGE_INV_PATH")"
printf '%s  %s\n' "$INV_SHA" "$AGE_INV_NAME" > "${AGE_INV_PATH}.sha256"
printf '{"encryption_format":"age","backup_type":"mysql","backup_filename":"%s","timestamp_utc":"%s","sha256_checksum":"%s"}\n' \
    "$AGE_INV_NAME" "$TS_INV" "$INV_SHA" > "${BDIR_INVSQL}/placement_management_docker_${TS_INV}.manifest.json"
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_INVSQL" --backup-file "$AGE_INV_PATH" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_invsql=$?
set -e
assert_nonzero "$rc_invsql" "invalid non-empty SQL without expected markers fails verification"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
