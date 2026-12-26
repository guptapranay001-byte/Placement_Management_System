#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd -P)"
BACKUP_SCRIPT="${SCRIPT_DIR}/backup-offer-letters.sh"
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

SAMPLE_TAR_GZ="${TMP_ROOT}/sample_offer_source.tar.gz"
SAMPLE_SRC_DIR="${TMP_ROOT}/sample_offer_src"
mkdir -p "${SAMPLE_SRC_DIR}/offer-1"
printf '%%PDF-1.4 mock offer letter\n' > "${SAMPLE_SRC_DIR}/offer-1/offer-letter.pdf"
tar -czf "$SAMPLE_TAR_GZ" -C "$SAMPLE_SRC_DIR" .

make_mock_age() {
    local bin_dir="$1"
    local mode="${2:-success}"
    mkdir -p "$bin_dir"
    cat > "${bin_dir}/age" <<EOF
#!/usr/bin/env bash
set -euo pipefail
MODE="${mode}"
out=""
while [[ \$# -gt 0 ]]; do
    if [[ "\$1" == "-o" ]]; then
        out="\$2"
        break
    fi
    shift
done
if [[ "\$MODE" == "fail" ]]; then
    [[ -n "\$out" ]] && printf 'partial-ciphertext' > "\$out"
    echo "age: mock encryption failure" >&2
    exit 4
fi
cat > /dev/null
printf 'MOCK-AGE-OFFER-CIPHERTEXT\n' > "\$out"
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
SAMPLE_TAR_GZ="${SAMPLE_TAR_GZ}"
[[ -n "\$CMD_LOG" ]] && printf '%s\n' "\$*" >> "\$CMD_LOG"
if [[ "\$1" == "volume" && "\$2" == "ls" ]]; then
    [[ "\$MODE" == "missing_volume" ]] && exit 0
    if [[ "\$MODE" == "ambiguous_volume" ]]; then
        echo "placement_management_system_hcl_offer_letter_storage"
        echo "placement_management_system_hcl_offer_letter_storage_extra"
        exit 0
    fi
    [[ "\$MODE" == "wrong_volume_name" ]] && { echo "other_project_offer_letter_storage"; exit 0; }
    echo "placement_management_system_hcl_offer_letter_storage"
    exit 0
fi
if [[ "\$1" == "volume" && "\$2" == "inspect" ]]; then
    [[ "\$MODE" == "wrong_project_label" ]] && { echo "placement_management_system_hcl_offer_letter_storage|other_project|offer_letter_storage"; exit 0; }
    [[ "\$MODE" == "missing_labels" ]] && { echo "placement_management_system_hcl_offer_letter_storage||"; exit 0; }
    echo "placement_management_system_hcl_offer_letter_storage|placement_management_system_hcl|offer_letter_storage"
    exit 0
fi
if [[ "\$1" == "image" && "\$2" == "inspect" ]]; then
    [[ "\$MODE" == "missing_helper_image" ]] && exit 1
    exit 0
fi
if [[ "\$1" == "run" ]]; then
    [[ "\$MODE" == "helper_fail" ]] && { echo "docker run: mock failure" >&2; exit 3; }
    cat "\$SAMPLE_TAR_GZ"
    exit 0
fi
exit 1
EOF
    chmod +x "${bin_dir}/docker"
}

MOCK_OK="${TMP_ROOT}/bin_ok"
CMD_LOG_1="${TMP_ROOT}/cmds_1.log"
make_mock_docker "$MOCK_OK" "success" "$CMD_LOG_1"
make_mock_age "$MOCK_OK" "success"

# 1. Successful encrypted archive, :ro, --pull=never, --network none, no plaintext .tar.gz, no secrets
BACKUP_OUT_1="${TMP_ROOT}/backups_1"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="$TEST_AGE_RECIPIENT" \
    bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_OUT_1" >/dev/null
AGE_FILE="$(find "$BACKUP_OUT_1" -name 'placement_management_system_hcl_offer_letter_storage_*.tar.gz.age' | head -n 1)"
SHA_FILE="${AGE_FILE}.sha256"
MANIFEST_FILE="${AGE_FILE%.tar.gz.age}.manifest.json"

assert_eq "1" "$([ -s "$AGE_FILE" ] && echo 1 || echo 0)" "creates non-empty .tar.gz.age archive"
assert_eq "0" "$(find "$BACKUP_OUT_1" -name '*.tar.gz' | wc -l | tr -d ' ')" "leaves zero plaintext .tar.gz artifacts"
assert_eq "1" "$([ -s "$SHA_FILE" ] && echo 1 || echo 0)" "creates .sha256 checksum file"
assert_eq "1" "$(grep -q '"encryption_format": "age"' "$MANIFEST_FILE" && grep -q '"backup_type": "offer_letter_volume"' "$MANIFEST_FILE" && echo 1 || echo 0)" "manifest records age encryption and offer_letter_volume type"
assert_eq "1" "$(grep -q 'placement_management_system_hcl_offer_letter_storage:/source:ro' "$CMD_LOG_1" && echo 1 || echo 0)" "mounts source volume read-only (:ro)"
assert_eq "1" "$(grep -q -- '--network none' "$CMD_LOG_1" && grep -q -- '--pull=never' "$CMD_LOG_1" && echo 1 || echo 0)" "uses --network none and --pull=never"
assert_eq "0" "$(grep -E 'volume rm|volume prune|compose down' "$CMD_LOG_1" >/dev/null && echo 1 || echo 0)" "executes no destructive Docker commands"
assert_eq "0" "$(grep -E 'AGE-SECRET-KEY-|MYSQL_PASSWORD|password=' "$MANIFEST_FILE" >/dev/null && echo 1 || echo 0)" "manifest contains no private keys or secrets"

# 2. Missing age, missing/invalid recipient, and age failure cleanup
BIN_NO_AGE="${TMP_ROOT}/bin_no_age"
mkdir -p "$BIN_NO_AGE"
for present in docker gzip tar shasum sha256sum date awk wc mkdir chmod rm mv sed head tr find dirname basename pwd cat grep; do
    if [[ "$present" == "docker" ]]; then
        cp "${MOCK_OK}/docker" "${BIN_NO_AGE}/docker"
    elif command -v "$present" >/dev/null 2>&1; then
        ln -sf "$(command -v "$present")" "${BIN_NO_AGE}/${present}"
    fi
done
set +e
PATH="$BIN_NO_AGE" /bin/bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_no_age" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_no_age=$?
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="" PLACETRACK_AGE_RECIPIENT_FILE="" \
    bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_no_recip" >/dev/null 2>&1
rc_no_recip=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_bad_recip" --age-recipient "invalid-recipient" >/dev/null 2>&1
rc_bad_recip=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_priv_recip" --age-recipient "AGE-SECRET-KEY-1QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ" >/dev/null 2>&1
rc_priv_recip=$?
set -e
assert_nonzero "$rc_no_age" "fails cleanly when age CLI is missing"
assert_nonzero "$rc_no_recip" "refuses missing age recipient"
assert_nonzero "$rc_bad_recip" "refuses invalid age recipient"
assert_nonzero "$rc_priv_recip" "refuses private key passed as recipient"

MOCK_AGE_FAIL="${TMP_ROOT}/bin_age_fail"
make_mock_docker "$MOCK_AGE_FAIL" "success"
make_mock_age "$MOCK_AGE_FAIL" "fail"
BACKUP_OUT_AGE_FAIL="${TMP_ROOT}/b_age_fail"
set +e
PATH="${MOCK_AGE_FAIL}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_OUT_AGE_FAIL" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_age_fail=$?
set -e
assert_nonzero "$rc_age_fail" "fails when age encryption exits non-zero"
assert_eq "0" "$(find "$BACKUP_OUT_AGE_FAIL" -maxdepth 1 -type f 2>/dev/null | wc -l | tr -d ' ')" "cleans up partial encrypted files on age failure"

# 3. Checksum mismatch & timestamp collision
MOCK_BAD_SHA="${TMP_ROOT}/bin_bad_sha"
make_mock_docker "$MOCK_BAD_SHA" "success"
make_mock_age "$MOCK_BAD_SHA" "success"
for tool in shasum sha256sum; do
    cat > "${MOCK_BAD_SHA}/${tool}" <<'EOF'
#!/usr/bin/env bash
[[ "$*" == *"-c"* ]] && exit 1
echo "0000000000000000000000000000000000000000000000000000000000000000  dummy.tar.gz.age"
EOF
    chmod +x "${MOCK_BAD_SHA}/${tool}"
done
BACKUP_OUT_BAD_SHA="${TMP_ROOT}/b_bad_sha"
set +e
PATH="${MOCK_BAD_SHA}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_OUT_BAD_SHA" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_sha=$?
set -e
assert_nonzero "$rc_sha" "fails on checksum verification mismatch"
assert_eq "0" "$(find "$BACKUP_OUT_BAD_SHA" -maxdepth 1 -type f 2>/dev/null | wc -l | tr -d ' ')" "cleans up encrypted artifact and sha256 on checksum failure"

MOCK_COLL="${TMP_ROOT}/bin_coll"
make_mock_docker "$MOCK_COLL" "success"
make_mock_age "$MOCK_COLL" "success"
cat > "${MOCK_COLL}/date" <<'EOF'
#!/usr/bin/env bash
[[ "${1:-}" == "-u" && "${2:-}" == "+%Y%m%dT%H%M%SZ" ]] && echo "20261226T000000Z" || /bin/date "$@"
EOF
chmod +x "${MOCK_COLL}/date"
BACKUP_OUT_COLL="${TMP_ROOT}/b_coll"
mkdir -p "$BACKUP_OUT_COLL"
printf 'existing-age-offer\n' > "${BACKUP_OUT_COLL}/placement_management_system_hcl_offer_letter_storage_20261226T000000Z.tar.gz.age"
set +e
PATH="${MOCK_COLL}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_OUT_COLL" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_coll=$?
set -e
assert_nonzero "$rc_coll" "refuses to overwrite existing timestamped .tar.gz.age"
assert_eq "existing-age-offer" "$(cat "${BACKUP_OUT_COLL}/placement_management_system_hcl_offer_letter_storage_20261226T000000Z.tar.gz.age")" "preserves existing .tar.gz.age"

# 4. Volume checks, repo exclusion, traversal, and lock
for bad_mode in missing_volume ambiguous_volume wrong_volume_name wrong_project_label missing_labels missing_helper_image helper_fail; do
    MOCK_B="${TMP_ROOT}/bin_${bad_mode}"
    make_mock_docker "$MOCK_B" "$bad_mode"
    make_mock_age "$MOCK_B" "success"
    set +e
    PATH="${MOCK_B}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_${bad_mode}" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_b=$?
    set -e
    assert_nonzero "$rc_b" "fails cleanly on $bad_mode"
done

REPO_BAD_DIR="${REPO_ROOT}/scripts/backup/should_not_exist_enc_offer"
set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$REPO_BAD_DIR" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_repo=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/a/../b" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_trav=$?
set -e
assert_nonzero "$rc_repo" "refuses destination inside Git repository"
assert_eq "0" "$([ -e "$REPO_BAD_DIR" ] && echo 1 || echo 0)" "does not create rejected directory inside Git repository"
assert_nonzero "$rc_trav" "refuses '..' path traversal segments"

BACKUP_OUT_LOCK="${TMP_ROOT}/b_lock"
mkdir -p "${BACKUP_OUT_LOCK}/.placetrack-backup.lock"
printf '818181\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/pid"
printf 'cleanup\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/operation"
printf 'owner-token-3\n' > "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/token"
set +e
LOCK_ERR="$(PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_OUT_LOCK" --age-recipient "$TEST_AGE_RECIPIENT" 2>&1 >/dev/null)"
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "refuses overlapping run when shared lock exists"
assert_eq "1" "$(printf '%s' "$LOCK_ERR" | grep -q 'pid=818181' && echo 1 || echo 0)" "reports stale lock PID"
assert_eq "owner-token-3" "$(cat "${BACKUP_OUT_LOCK}/.placetrack-backup.lock/token")" "preserves existing lock ownership metadata"
rm -rf "${BACKUP_OUT_LOCK}/.placetrack-backup.lock"

# 5. Restored Phase 8B.4 coverage: missing docker/gzip/tar, invalid inputs, missing explicit --env-file
for missing_tool in docker gzip tar; do
    BIN_MISSING="${TMP_ROOT}/bin_no_${missing_tool}"
    mkdir -p "$BIN_MISSING"
    for present in docker gzip tar age shasum sha256sum date awk wc mkdir chmod rm mv sed head tr find dirname basename pwd cat grep; do
        [[ "$present" == "$missing_tool" ]] && continue
        if [[ "$present" == "docker" || "$present" == "age" ]]; then
            cp "${MOCK_OK}/${present}" "${BIN_MISSING}/${present}"
        elif command -v "$present" >/dev/null 2>&1; then
            ln -sf "$(command -v "$present")" "${BIN_MISSING}/${present}"
        fi
    done
    set +e
    PATH="$BIN_MISSING" /bin/bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_no_${missing_tool}" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_mt=$?
    set -e
    assert_nonzero "$rc_mt" "fails cleanly when $missing_tool is missing from PATH"
done

for bad_val in 'bad"quote' 'bad\slash' 'bad space' 'bad/path'; do
    set +e
    PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_bad_in" --project-name "$bad_val" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_p=$?
    PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_bad_in" --volume-key "$bad_val" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
    rc_v=$?
    set -e
    assert_nonzero "$rc_p" "rejects invalid project name ($bad_val)"
    assert_nonzero "$rc_v" "rejects invalid volume key ($bad_val)"
done
set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_bad_in" --helper-image 'bad image;rm' --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_img=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --env-file "${TMP_ROOT}/missing.env" --backup-dir "${TMP_ROOT}/b_menv" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_menv=$?
set -e
assert_nonzero "$rc_img" "rejects invalid helper image name"
assert_nonzero "$rc_menv" "rejects explicit missing --env-file"

# 6. Recipient-file & CLI precedence coverage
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
    bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_RF_CLI" --age-recipient-file "$RECIP_FILE_OK" >/dev/null
assert_eq "1" "$([ -n "$(find "$BACKUP_RF_CLI" -name '*.tar.gz.age' | head -n 1)" ] && echo 1 || echo 0)" "succeeds with --age-recipient-file"

BACKUP_RF_ENV="${TMP_ROOT}/b_rf_env"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="" PLACETRACK_AGE_RECIPIENT_FILE="$RECIP_FILE_OK" \
    bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_RF_ENV" >/dev/null
assert_eq "1" "$([ -n "$(find "$BACKUP_RF_ENV" -name '*.tar.gz.age' | head -n 1)" ] && echo 1 || echo 0)" "succeeds with PLACETRACK_AGE_RECIPIENT_FILE"

BACKUP_RF_PREC="${TMP_ROOT}/b_rf_prec"
PATH="${MOCK_OK}:$PATH" PLACETRACK_AGE_RECIPIENT="$TEST_AGE_RECIPIENT" PLACETRACK_AGE_RECIPIENT_FILE="" \
    bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_RF_PREC" --age-recipient-file "$RECIP_FILE_2" >/dev/null
MANIFEST_PREC="$(find "$BACKUP_RF_PREC" -name '*.manifest.json' | head -n 1)"
assert_eq "1" "$(grep -q "\"age_recipient\": \"${TEST_AGE_RECIPIENT_2}\"" "$MANIFEST_PREC" && echo 1 || echo 0)" "CLI --age-recipient-file overrides PLACETRACK_AGE_RECIPIENT"

set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_rf_miss" --age-recipient-file "${TMP_ROOT}/no_such_recip.pub" >/dev/null 2>&1
rc_rf_miss=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_rf_unread" --age-recipient-file "$RECIP_FILE_UNREADABLE" >/dev/null 2>&1
rc_rf_unread=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_rf_empty" --age-recipient-file "$RECIP_FILE_EMPTY" >/dev/null 2>&1
rc_rf_empty=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_rf_priv" --age-recipient-file "$RECIP_FILE_PRIV" >/dev/null 2>&1
rc_rf_priv=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_rf_bad" --age-recipient-file "$RECIP_FILE_BAD" >/dev/null 2>&1
rc_rf_bad=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_rf_ambig" --age-recipient "$TEST_AGE_RECIPIENT" --age-recipient-file "$RECIP_FILE_OK" >/dev/null 2>&1
rc_rf_ambig=$?
set -e
chmod 600 "$RECIP_FILE_UNREADABLE"
assert_nonzero "$rc_rf_miss" "rejects missing recipient file"
assert_nonzero "$rc_rf_unread" "rejects unreadable recipient file"
assert_nonzero "$rc_rf_empty" "rejects empty recipient file"
assert_nonzero "$rc_rf_priv" "rejects private key inside recipient file"
assert_nonzero "$rc_rf_bad" "rejects invalid public key inside recipient file"
assert_nonzero "$rc_rf_ambig" "rejects ambiguous --age-recipient + --age-recipient-file"

# 6b. Post-quantum age1pq1... recipient validation (age 1.4.0)
TEST_PQ_VALID="age1pq1$(printf '%01952d' 0 | tr '0' 'q')"
TEST_PQ_TRUNC="age1pq1$(printf '%0100d' 0 | tr '0' 'q')"
TEST_PQ_BADCHAR="age1pq1$(printf '%01951d' 0 | tr '0' 'q')b"
TEST_PQ_BADPREF="age1pqq$(printf '%01952d' 0 | tr '0' 'q')"
RECIP_FILE_PQ="${TMP_ROOT}/recip_pq.pub"
printf '%s\n' "$TEST_PQ_VALID" > "$RECIP_FILE_PQ"

BACKUP_PQ_OK="${TMP_ROOT}/b_pq_ok"
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_PQ_OK" --age-recipient-file "$RECIP_FILE_PQ" >/dev/null
assert_eq "1" "$([ -n "$(find "$BACKUP_PQ_OK" -name '*.tar.gz.age' | head -n 1)" ] && echo 1 || echo 0)" "accepts valid 1959-char age1pq1 post-quantum recipient file"

set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_pq_trunc" --age-recipient "$TEST_PQ_TRUNC" >/dev/null 2>&1
rc_pq_trunc=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_pq_badchar" --age-recipient "$TEST_PQ_BADCHAR" >/dev/null 2>&1
rc_pq_badchar=$?
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "${TMP_ROOT}/b_pq_badpref" --age-recipient "$TEST_PQ_BADPREF" >/dev/null 2>&1
rc_pq_badpref=$?
set -e
assert_nonzero "$rc_pq_trunc" "rejects truncated age1pq1 post-quantum recipient"
assert_nonzero "$rc_pq_badchar" "rejects age1pq1 recipient with invalid Bech32 character"
assert_nonzero "$rc_pq_badpref" "rejects malformed post-quantum recipient prefix"

# 7. Explicit --timestamp validation & acceptance
BACKUP_TS_OK="${TMP_ROOT}/b_ts_ok"
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_TS_OK" --timestamp "20261226T022000Z" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null
assert_eq "1" "$([ -f "${BACKUP_TS_OK}/placement_management_system_hcl_offer_letter_storage_20261226T022000Z.tar.gz.age" ] && echo 1 || echo 0)" "creates offer-letter backup with explicit --timestamp"
set +e
PATH="${MOCK_OK}:$PATH" bash "$BACKUP_SCRIPT" --backup-dir "$BACKUP_TS_OK" --timestamp "bad-ts" --age-recipient "$TEST_AGE_RECIPIENT" >/dev/null 2>&1
rc_bad_ts=$?
set -e
assert_nonzero "$rc_bad_ts" "rejects invalid --timestamp on backup-offer-letters.sh"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
