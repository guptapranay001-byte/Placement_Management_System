#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd -P)"
ORCH_SCRIPT="${SCRIPT_DIR}/backup-all.sh"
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

make_mock_scripts() {
    local sdir="$1"
    local fail_which="${2:-none}"
    local call_log="$3"
    mkdir -p "$sdir"

    for name in backup-docker.sh backup-resumes.sh backup-offer-letters.sh; do
        cat > "${sdir}/${name}" <<EOF
#!/usr/bin/env bash
set -euo pipefail
printf '%s %s\n' "${name}" "\$*" >> "${call_log}"
if [[ "${fail_which}" == "${name}" ]]; then
    exit 9
fi
exit 0
EOF
        chmod +x "${sdir}/${name}"
    done
}

# 1. Sequential execution, non-secret summary, no plaintext artifacts
SCRIPTS_OK="${TMP_ROOT}/scripts_ok"
CALL_LOG_1="${TMP_ROOT}/calls_1.log"
make_mock_scripts "$SCRIPTS_OK" "none" "$CALL_LOG_1"
BACKUP_OUT_1="${TMP_ROOT}/backups_1"
OUT_1="$(bash "$ORCH_SCRIPT" --scripts-dir "$SCRIPTS_OK" --backup-dir "$BACKUP_OUT_1" --env-file "${TMP_ROOT}/fake.env" --helper-image "local-img" --age-recipient "$TEST_AGE_RECIPIENT" 2>&1)"

assert_eq "3" "$(wc -l < "$CALL_LOG_1" | tr -d ' ')" "executes all three backup scripts"
assert_eq "backup-docker.sh" "$(sed -n '1p' "$CALL_LOG_1" | awk '{print $1}')" "runs MySQL backup first"
assert_eq "backup-resumes.sh" "$(sed -n '2p' "$CALL_LOG_1" | awk '{print $1}')" "runs resume backup second"
assert_eq "backup-offer-letters.sh" "$(sed -n '3p' "$CALL_LOG_1" | awk '{print $1}')" "runs offer-letter backup third"
assert_eq "1" "$(printf '%s' "$OUT_1" | grep -q 'mysql=SUCCESS, resumes=SUCCESS, offer_letters=SUCCESS' && echo 1 || echo 0)" "prints non-secret completion summary"
assert_eq "0" "$(printf '%s' "$OUT_1" | grep -E 'AGE-SECRET-KEY-|MYSQL_PASSWORD|password=' >/dev/null && echo 1 || echo 0)" "summary contains no secrets"
assert_eq "0" "$(find "$BACKUP_OUT_1" -type f | wc -l | tr -d ' ')" "creates no plaintext intermediate files"
assert_eq "0" "$(grep -q -- '--project-name' "$CALL_LOG_1" && echo 1 || echo 0)" "omits --project-name when not explicitly supplied"
assert_eq "0" "$([ -d "${BACKUP_OUT_1}/.placetrack-backup.lock" ] && echo 1 || echo 0)" "releases shared lock after successful orchestration"

TS_1="$(sed -n '1p' "$CALL_LOG_1" | sed -n 's/.*--timestamp \([0-9]\{8\}T[0-9]\{6\}Z\).*/\1/p')"
TS_2="$(sed -n '2p' "$CALL_LOG_1" | sed -n 's/.*--timestamp \([0-9]\{8\}T[0-9]\{6\}Z\).*/\1/p')"
TS_3="$(sed -n '3p' "$CALL_LOG_1" | sed -n 's/.*--timestamp \([0-9]\{8\}T[0-9]\{6\}Z\).*/\1/p')"
assert_eq "1" "$([ -n "$TS_1" ] && echo 1 || echo 0)" "generates valid UTC timestamp for child scripts"
assert_eq "$TS_1" "$TS_2" "passes identical timestamp to MySQL and resume scripts"
assert_eq "$TS_1" "$TS_3" "passes identical timestamp to MySQL and offer-letter scripts"

set +e
bash "$ORCH_SCRIPT" --scripts-dir "$SCRIPTS_OK" --backup-dir "$BACKUP_OUT_1" --timestamp "invalid-ts" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_bad_ts=$?
set -e
assert_nonzero "$rc_bad_ts" "rejects invalid --timestamp format"

# 1b. Explicit --project-name IS forwarded to all three child scripts
CALL_LOG_EXP="${TMP_ROOT}/calls_exp.log"
SCRIPTS_EXP="${TMP_ROOT}/scripts_exp"
make_mock_scripts "$SCRIPTS_EXP" "none" "$CALL_LOG_EXP"
bash "$ORCH_SCRIPT" --scripts-dir "$SCRIPTS_EXP" --backup-dir "${TMP_ROOT}/backups_exp" --env-file "${TMP_ROOT}/fake.env" --project-name "custom_proj" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null
assert_eq "3" "$(grep -c -- '--project-name custom_proj' "$CALL_LOG_EXP" | tr -d ' ')" "forwards explicit --project-name to all child scripts"

# 2. Failure in each individual script stops immediately
for fail_target in backup-docker.sh backup-resumes.sh backup-offer-letters.sh; do
    SCRIPTS_FAIL="${TMP_ROOT}/scripts_fail_${fail_target}"
    CALL_LOG_F="${TMP_ROOT}/calls_${fail_target}.log"
    make_mock_scripts "$SCRIPTS_FAIL" "$fail_target" "$CALL_LOG_F"
    set +e
    OUT_F="$(bash "$ORCH_SCRIPT" --scripts-dir "$SCRIPTS_FAIL" --backup-dir "${TMP_ROOT}/b_${fail_target}" --age-recipient "$TEST_AGE_RECIPIENT" 2>&1)"
    rc_f=$?
    set -e
    assert_nonzero "$rc_f" "fails when $fail_target fails"
    assert_eq "0" "$(printf '%s' "$OUT_F" | grep -q 'Full backup completed successfully' && echo 1 || echo 0)" "never reports success when $fail_target fails"
done

# Verify backup-docker.sh failure stops before resumes/offer-letters
assert_eq "1" "$(wc -l < "${TMP_ROOT}/calls_backup-docker.sh.log" | tr -d ' ')" "stops immediately when MySQL backup fails"
# Verify backup-resumes.sh failure stops before offer-letters
assert_eq "2" "$(wc -l < "${TMP_ROOT}/calls_backup-resumes.sh.log" | tr -d ' ')" "stops immediately when resume backup fails"

# 3. Overlapping full backup run prevention, lock preservation, interrupted lock release, & repo exclusion
BACKUP_OUT_LOCK="${TMP_ROOT}/b_lock"
mkdir -p "${BACKUP_OUT_LOCK}/.placetrack-backup.lock"
printf '515151\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/pid"
printf 'cleanup\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/operation"
printf 'orch-token-1\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/token"
set +e
LOCK_OUT="$(bash "$ORCH_SCRIPT" --scripts-dir "$SCRIPTS_OK" --backup-dir "$BACKUP_OUT_LOCK" --age-recipient "$TEST_AGE_RECIPIENT" 2>&1)"
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "prevents overlapping full backup run"
assert_eq "1" "$(printf '%s' "$LOCK_OUT" | grep -q 'pid=515151' && echo 1 || echo 0)" "reports lock PID"
assert_eq "orch-token-1" "$(cat "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/token")" "preserves existing lock token"
rm -rf "${BACKUP_OUT_LOCK}/.placetrack-backup.lock"

# Failed child script still releases orchestrator's own shared lock
assert_eq "0" "$([ -d "${TMP_ROOT}/b_backup-docker.sh/.placetrack-backup.lock" ] && echo 1 || echo 0)" "releases shared lock after child failure"

REPO_BAD_DIR="${REPO_ROOT}/scripts/backup/should_not_exist_all_dir"
set +e
bash "$ORCH_SCRIPT" --scripts-dir "$SCRIPTS_OK" --backup-dir "$REPO_BAD_DIR" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_repo=$?
set -e
assert_nonzero "$rc_repo" "refuses destination inside Git repository"
assert_eq "0" "$([ -e "$REPO_BAD_DIR" ] && echo 1 || echo 0)" "does not create rejected directory inside repo"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
