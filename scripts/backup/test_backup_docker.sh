#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd -P)"
BACKUP_SCRIPT="${SCRIPT_DIR}/backup-docker.sh"
TEST_AGE_RECIPIENT="age1ql3z7hjy54pw3hyww5ayyfg7zqgvc7w3j2elw8zmrj2kg5sfn9aqmcac8p"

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

make_mock_age() {
    local bin_dir="$1"
    local mode="${2:-success}"
    mkdir -p "$bin_dir"
    cat > "${bin_dir}/age" <<EOF
#!/usr/bin/env bash
set -euo pipefail
MODE="${mode}"
if [[ "\$MODE" == "fail" ]]; then
    out=""
    while [[ \$# -gt 0 ]]; do
        if [[ "\$1" == "-o" ]]; then
            out="\$2"
            break
        fi
        shift
    done
    if [[ -n "\$out" ]]; then
        printf 'partial-ciphertext' > "\$out"
    fi
    echo "age: mock encryption failure" >&2
    exit 4
fi
out=""
while [[ \$# -gt 0 ]]; do
    if [[ "\$1" == "-o" ]]; then
        out="\$2"
        break
    fi
    shift
done
cat > /dev/null
printf 'MOCK-AGE-CIPHERTEXT\n' > "\$out"
EOF
    chmod +x "${bin_dir}/age"
}

make_mock_docker() {
    local bin_dir="$1"
    local mode="${2:-success}"
    local args_log="${3:-}"
    mkdir -p "$bin_dir"
    cat > "${bin_dir}/docker" <<EOF
#!/usr/bin/env bash
set -euo pipefail
MODE="${mode}"
ARGS_LOG="${args_log}"
if [[ -n "\$ARGS_LOG" ]]; then
    printf '%s\n' "\$*" >> "\$ARGS_LOG"
fi
if [[ "\$1" == "compose" ]]; then
    [[ "\$MODE" == "no_container" ]] && exit 0
    echo "mock-mysql-container-id"
    exit 0
fi
if [[ "\$1" == "inspect" ]]; then
    [[ "\$MODE" == "unhealthy" ]] && echo "true starting" || echo "true healthy"
    exit 0
fi
if [[ "\$1" == "exec" ]]; then
    shift 2
    if [[ "\${1:-}" == "printenv" && "\${2:-}" == "MYSQL_DATABASE" ]]; then
        [[ "\$MODE" == "wrong_container_db" ]] && echo "placement_management" || echo "placement_management_docker"
        exit 0
    fi
    if [[ "\$MODE" == "dump_fail" ]]; then
        echo "mysqldump: mock error" >&2
        exit 2
    fi
    printf -- '-- Mock MySQL dump\nCREATE TABLE users (id BIGINT PRIMARY KEY);\n'
    exit 0
fi
exit 1
EOF
    chmod +x "${bin_dir}/docker"
}

VALID_ENV="${TMP_ROOT}/valid.env"
printf 'MYSQL_DATABASE=placement_management_docker\n' > "$VALID_ENV"
WRONG_ENV="${TMP_ROOT}/wrong.env"
printf 'MYSQL_DATABASE=placement_management\n' > "$WRONG_ENV"

MOCK_OK="${TMP_ROOT}/bin_ok"
ARGS_LOG_1="${TMP_ROOT}/docker_args_1.log"
make_mock_docker "$MOCK_OK" "success" "$ARGS_LOG_1"
make_mock_age "$MOCK_OK" "success"

# 1. Successful encrypted backup, no plaintext .sql.gz, manifest accuracy, no secrets
BACKUP_OUT_1="${TMP_ROOT}/backups_1"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="$TEST_AGE_RECIPIENT" \
    bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_OUT_1" >/dev/null
AGE_FILE="$(find "$BACKUP_OUT_1" -name 'placement_management_docker_*.sql.gz.age' | head -n 1)"
SHA_FILE="${AGE_FILE}.sha256"
MANIFEST_FILE="${AGE_FILE%.sql.gz.age}.manifest.json"
PLAINTEXT_COUNT="$(find "$BACKUP_OUT_1" -name '*.sql.gz' | wc -l | tr -d ' ')"

assert_eq "1" "$([ -s "$AGE_FILE" ] && echo 1 || echo 0)" "creates non-empty .sql.gz.age encrypted archive"
assert_eq "0" "$PLAINTEXT_COUNT" "leaves zero plaintext .sql.gz artifacts"
assert_eq "1" "$([ -s "$SHA_FILE" ] && echo 1 || echo 0)" "creates .sha256 checksum file"
assert_eq "1" "$(grep -q '"encryption_format": "age"' "$MANIFEST_FILE" && grep -q '"backup_type": "mysql"' "$MANIFEST_FILE" && echo 1 || echo 0)" "manifest records age encryption and mysql type"
assert_eq "0" "$(grep -E 'AGE-SECRET-KEY-|MYSQL_PASSWORD|password=' "$MANIFEST_FILE" >/dev/null && echo 1 || echo 0)" "manifest contains no private keys or secrets"
assert_eq "0" "$(grep -E -- '(^|[[:space:]])-p[^[:space:]]|--password=' "$ARGS_LOG_1" >/dev/null && echo 1 || echo 0)" "host Docker CLI args contain no password"

# 2. Missing age executable
BIN_NO_AGE="${TMP_ROOT}/bin_no_age"
mkdir -p "$BIN_NO_AGE"
for present in docker gzip shasum sha256sum date awk wc mkdir chmod rm mv sed head tr find dirname basename pwd cat grep; do
    if [[ "$present" == "docker" ]]; then
        cp "${MOCK_OK}/docker" "${BIN_NO_AGE}/docker"
    elif command -v "$present" >/dev/null 2>&1; then
        ln -sf "$(command -v "$present")" "${BIN_NO_AGE}/${present}"
    fi
done
set +e
PATH="$BIN_NO_AGE" /bin/bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/backups_no_age" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc=$?
set -e
assert_nonzero "$rc" "fails cleanly when age CLI is missing"

# 3. Missing and invalid age recipient configuration
set +e
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="" PLACETRACK_AGE_RECIPIENT_FILE="" \
    bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/backups_no_recip" >/dev/null 2>&1
rc_empty=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/backups_bad_recip" --age-recipient "not-an-age-key" >/dev/null 2>&1
rc_bad=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/backups_priv_recip" --age-recipient "AGE-SECRET-KEY-1QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ" >/dev/null 2>&1
rc_priv=$?
set -e
assert_nonzero "$rc_empty" "refuses missing age recipient"
assert_nonzero "$rc_bad" "refuses invalid age recipient"
assert_nonzero "$rc_priv" "refuses private key passed as recipient"

# 4. age encryption failure cleans up partial .tmp.*.age file
MOCK_AGE_FAIL="${TMP_ROOT}/bin_age_fail"
make_mock_docker "$MOCK_AGE_FAIL" "success"
make_mock_age "$MOCK_AGE_FAIL" "fail"
BACKUP_OUT_AGE_FAIL="${TMP_ROOT}/backups_age_fail"
set +e
PATH="${MOCK_AGE_FAIL}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_OUT_AGE_FAIL" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc=$?
set -e
assert_nonzero "$rc" "fails when age encryption exits non-zero"
assert_eq "0" "$(find "$BACKUP_OUT_AGE_FAIL" -maxdepth 1 -type f 2>/dev/null | wc -l | tr -d ' ')" "cleans up partial encrypted temp files on age failure"

# 5. Checksum mismatch
MOCK_BAD_SHA="${TMP_ROOT}/bin_bad_sha"
make_mock_docker "$MOCK_BAD_SHA" "success"
make_mock_age "$MOCK_BAD_SHA" "success"
for tool in shasum sha256sum; do
    cat > "${MOCK_BAD_SHA}/${tool}" <<'EOF'
#!/usr/bin/env bash
[[ "$*" == *"-c"* ]] && exit 1
echo "0000000000000000000000000000000000000000000000000000000000000000  dummy.sql.gz.age"
EOF
    chmod +x "${MOCK_BAD_SHA}/${tool}"
done
BACKUP_OUT_BAD_SHA="${TMP_ROOT}/backups_bad_sha"
set +e
PATH="${MOCK_BAD_SHA}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_OUT_BAD_SHA" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc=$?
set -e
assert_nonzero "$rc" "fails on encrypted artifact checksum mismatch"
assert_eq "0" "$(find "$BACKUP_OUT_BAD_SHA" -maxdepth 1 -type f 2>/dev/null | wc -l | tr -d ' ')" "cleans up encrypted artifact and sha256 on checksum failure"

# 6. Timestamp collision preserves existing .age backup
MOCK_COLLISION="${TMP_ROOT}/bin_collision"
make_mock_docker "$MOCK_COLLISION" "success"
make_mock_age "$MOCK_COLLISION" "success"
cat > "${MOCK_COLLISION}/date" <<'EOF'
#!/usr/bin/env bash
if [[ "${1:-}" == "-u" && "${2:-}" == "+%Y%m%dT%H%M%SZ" ]]; then
    echo "20261226T000000Z"
else
    /bin/date "$@"
fi
EOF
chmod +x "${MOCK_COLLISION}/date"
BACKUP_OUT_COLL="${TMP_ROOT}/backups_coll"
mkdir -p "$BACKUP_OUT_COLL"
printf 'existing-age-sentinel\n' > "${BACKUP_OUT_COLL}/placement_management_docker_20261226T000000Z.sql.gz.age"
set +e
PATH="${MOCK_COLLISION}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_OUT_COLL" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc=$?
set -e
assert_nonzero "$rc" "refuses to overwrite existing timestamped .sql.gz.age artifact"
assert_eq "existing-age-sentinel" "$(cat "${BACKUP_OUT_COLL}/placement_management_docker_20261226T000000Z.sql.gz.age")" "preserves existing .sql.gz.age artifact"

# 7. Core safety guards (wrong DB, repo exclusion, unhealthy/missing container, dump fail, lock)
NONEXISTENT_REPO_SUBDIR="${REPO_ROOT}/scripts/backup/should_not_exist_enc_db"
set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$WRONG_ENV" --backup-dir "${TMP_ROOT}/b_wrong" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_wenv=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$NONEXISTENT_REPO_SUBDIR" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_repo=$?
set -e
assert_nonzero "$rc_wenv" "refuses wrong MYSQL_DATABASE in env file"
assert_nonzero "$rc_repo" "refuses destination inside Git repository"
assert_eq "0" "$([ -e "$NONEXISTENT_REPO_SUBDIR" ] && echo 1 || echo 0)" "does not create rejected directory inside Git repository"

for mode in no_container unhealthy wrong_container_db dump_fail; do
    MOCK_M="${TMP_ROOT}/bin_${mode}"
    make_mock_docker "$MOCK_M" "$mode"
    make_mock_age "$MOCK_M" "success"
    set +e
    PATH="${MOCK_M}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_${mode}" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_m=$?
    set -e
    assert_nonzero "$rc_m" "fails cleanly on $mode"
done

BACKUP_OUT_LOCK="${TMP_ROOT}/backups_lock"
mkdir -p "${BACKUP_OUT_LOCK}/.placetrack-backup.lock"
printf '424242\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/pid"
printf 'cleanup\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/operation"
printf 'owner-token-1\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/token"
set +e
LOCK_ERR="$(PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_OUT_LOCK" --age-recipient "$TEST_AGE_RECIPIENT" 2>&1 >/dev/null)"
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "refuses overlapping run when shared lock exists"
assert_eq "1" "$(printf '%s' "$LOCK_ERR" | grep -q 'pid=424242' && echo 1 || echo 0)" "reports stale lock PID"
assert_eq "owner-token-1" "$(cat "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/token")" "preserves existing lock ownership metadata"
rm -rf "${BACKUP_OUT_LOCK}/.placetrack-backup.lock"

# 8. Restored Phase 8B.2 coverage: missing docker/gzip, missing env-file, invalid project/service, '..' traversal
for missing_tool in docker gzip; do
    BIN_MISSING="${TMP_ROOT}/bin_no_${missing_tool}"
    mkdir -p "$BIN_MISSING"
    for present in docker gzip age shasum sha256sum date awk wc mkdir chmod rm mv sed head tr find dirname basename pwd cat grep; do
        [[ "$present" == "$missing_tool" ]] && continue
        if [[ "$present" == "docker" || "$present" == "age" ]]; then
            cp "${MOCK_OK}/${present}" "${BIN_MISSING}/${present}"
        elif command -v "$present" >/dev/null 2>&1; then
            ln -sf "$(command -v "$present")" "${BIN_MISSING}/${present}"
        fi
    done
    set +e
    PATH="$BIN_MISSING" /bin/bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_no_${missing_tool}" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_mt=$?
    set -e
    assert_nonzero "$rc_mt" "fails cleanly when $missing_tool is missing from PATH"
done

set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "${TMP_ROOT}/missing.env" --backup-dir "${TMP_ROOT}/b_missing_env" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_menv=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/a/../b" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_trav=$?
set -e
assert_nonzero "$rc_menv" "refuses missing env file"
assert_nonzero "$rc_trav" "rejects '..' path traversal segments"

for bad_name in 'bad"quote' 'bad\slash' 'bad space' 'bad/path'; do
    set +e
    PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_bad_name" --project-name "$bad_name" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_p=$?
    PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_bad_name" --service "$bad_name" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_s=$?
    set -e
    assert_nonzero "$rc_p" "rejects invalid project name ($bad_name)"
    assert_nonzero "$rc_s" "rejects invalid service name ($bad_name)"
done

# 9. Recipient-file & CLI precedence coverage
TEST_AGE_RECIPIENT_2="age1zvkyc5w2m58g5t8k8q7y6r9p4x3z2n8m7l6k5j4h3g2f1d0s9a8q7w6e5r"
RECIP_FILE_OK="${TMP_ROOT}/recip_ok.pub"
printf '# comment line\n%s\n' "$TEST_AGE_RECIPIENT" > "$RECIP_FILE_OK"
RECIP_FILE_2="${TMP_ROOT}/recip_2.pub"
printf '%s\n' "$TEST_AGE_RECIPIENT_2" > "$RECIP_FILE_2"
RECIP_FILE_EMPTY="${TMP_ROOT}/recip_empty.pub"
printf '# only comment\n\n' > "$RECIP_FILE_EMPTY"
RECIP_FILE_PRIV="${TMP_ROOT}/recip_priv.key"
printf 'AGE-SECRET-KEY-1QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ\n' > "$RECIP_FILE_PRIV"
RECIP_FILE_BAD="${TMP_ROOT}/recip_bad.pub"
printf 'not-a-valid-age-key\n' > "$RECIP_FILE_BAD"
RECIP_FILE_UNREADABLE="${TMP_ROOT}/recip_unread.pub"
printf '%s\n' "$TEST_AGE_RECIPIENT" > "$RECIP_FILE_UNREADABLE"
chmod 000 "$RECIP_FILE_UNREADABLE"

BACKUP_RF_CLI="${TMP_ROOT}/b_rf_cli"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="" PLACETRACK_AGE_RECIPIENT_FILE="" \
    bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_RF_CLI" --age-recipient-file "$RECIP_FILE_OK" >/dev/null
assert_eq "1" "$([ -n "$(find "$BACKUP_RF_CLI" -name '*.sql.gz.age' | head -n 1)" ] && echo 1 || echo 0)" "succeeds with --age-recipient-file"

BACKUP_RF_ENV="${TMP_ROOT}/b_rf_env"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="" PLACETRACK_AGE_RECIPIENT_FILE="$RECIP_FILE_OK" \
    bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_RF_ENV" >/dev/null
assert_eq "1" "$([ -n "$(find "$BACKUP_RF_ENV" -name '*.sql.gz.age' | head -n 1)" ] && echo 1 || echo 0)" "succeeds with PLACETRACK_AGE_RECIPIENT_FILE"

BACKUP_RF_PREC="${TMP_ROOT}/b_rf_prec"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="$TEST_AGE_RECIPIENT" PLACETRACK_AGE_RECIPIENT_FILE="" \
    bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_RF_PREC" --age-recipient-file "$RECIP_FILE_2" >/dev/null
MANIFEST_PREC="$(find "$BACKUP_RF_PREC" -name '*.manifest.json' | head -n 1)"
assert_eq "1" "$(grep -q "\"age_recipient\": \"${TEST_AGE_RECIPIENT_2}\"" "$MANIFEST_PREC" && echo 1 || echo 0)" "CLI --age-recipient-file overrides PLACETRACK_AGE_RECIPIENT"

set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_rf_miss" --age-recipient-file "${TMP_ROOT}/no_such_recip.pub" >/dev/null 2>&1
rc_rf_miss=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_rf_unread" --age-recipient-file "$RECIP_FILE_UNREADABLE" >/dev/null 2>&1
rc_rf_unread=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_rf_empty" --age-recipient-file "$RECIP_FILE_EMPTY" >/dev/null 2>&1
rc_rf_empty=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_rf_priv" --age-recipient-file "$RECIP_FILE_PRIV" >/dev/null 2>&1
rc_rf_priv=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_rf_bad" --age-recipient-file "$RECIP_FILE_BAD" >/dev/null 2>&1
rc_rf_bad=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_rf_ambig" --age-recipient "$TEST_AGE_RECIPIENT" --age-recipient-file "$RECIP_FILE_OK" >/dev/null 2>&1
rc_rf_ambig=$?
set -e
chmod 600 "$RECIP_FILE_UNREADABLE"
assert_nonzero "$rc_rf_miss" "rejects missing recipient file"
assert_nonzero "$rc_rf_unread" "rejects unreadable recipient file"
assert_nonzero "$rc_rf_empty" "rejects empty recipient file"
assert_nonzero "$rc_rf_priv" "rejects private key inside recipient file"
assert_nonzero "$rc_rf_bad" "rejects invalid public key inside recipient file"
assert_nonzero "$rc_rf_ambig" "rejects ambiguous --age-recipient + --age-recipient-file"

# 9b. Post-quantum age1pq1... recipient validation (age 1.4.0)
TEST_PQ_VALID="age1pq1$(printf '%01952d' 0 | tr '0' 'q')"
TEST_PQ_TRUNC="age1pq1$(printf '%0100d' 0 | tr '0' 'q')"
TEST_PQ_BADCHAR="age1pq1$(printf '%01951d' 0 | tr '0' 'q')b"
TEST_PQ_BADPREF="age1pqq$(printf '%01952d' 0 | tr '0' 'q')"
RECIP_FILE_PQ="${TMP_ROOT}/recip_pq.pub"
printf '%s\n' "$TEST_PQ_VALID" > "$RECIP_FILE_PQ"

BACKUP_PQ_OK="${TMP_ROOT}/b_pq_ok"
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_PQ_OK" --age-recipient-file "$RECIP_FILE_PQ" >/dev/null
assert_eq "1" "$([ -n "$(find "$BACKUP_PQ_OK" -name '*.sql.gz.age' | head -n 1)" ] && echo 1 || echo 0)" "accepts valid 1959-char age1pq1 post-quantum recipient file"

set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_pq_trunc" --age-recipient "$TEST_PQ_TRUNC" >/dev/null 2>&1
rc_pq_trunc=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_pq_badchar" --age-recipient "$TEST_PQ_BADCHAR" >/dev/null 2>&1
rc_pq_badchar=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "${TMP_ROOT}/b_pq_badpref" --age-recipient "$TEST_PQ_BADPREF" >/dev/null 2>&1
rc_pq_badpref=$?
set -e
assert_nonzero "$rc_pq_trunc" "rejects truncated age1pq1 post-quantum recipient"
assert_nonzero "$rc_pq_badchar" "rejects age1pq1 recipient with invalid Bech32 character"
assert_nonzero "$rc_pq_badpref" "rejects malformed post-quantum recipient prefix"

# 10. Explicit --timestamp validation & acceptance
BACKUP_TS_OK="${TMP_ROOT}/b_ts_ok"
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_TS_OK" --timestamp "20261226T022000Z" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null
assert_eq "1" "$([ -f "${BACKUP_TS_OK}/placement_management_docker_20261226T022000Z.sql.gz.age" ] && echo 1 || echo 0)" "creates MySQL backup with explicit --timestamp"
set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "$VALID_ENV" --backup-dir "$BACKUP_TS_OK" --timestamp "bad-ts" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_bad_ts=$?
set -e
assert_nonzero "$rc_bad_ts" "rejects invalid --timestamp on backup-docker.sh"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
