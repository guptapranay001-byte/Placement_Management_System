#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
ORCH_SCRIPT="${SCRIPT_DIR}/restore-all.sh"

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

BDIR="${TMP_ROOT}/backups"
mkdir -p "$BDIR"
chmod 700 "$BDIR"
TS="20261226T021500Z"
PROJ="placement_management_system_hcl"

MY_AGE="${BDIR}/placement_management_docker_${TS}.sql.gz.age"
RES_AGE="${BDIR}/${PROJ}_resume_storage_${TS}.tar.gz.age"
OFF_AGE="${BDIR}/${PROJ}_offer_letter_storage_${TS}.tar.gz.age"

printf 'DB\n' > "$MY_AGE"
printf 'RES\n' > "$RES_AGE"
printf 'OFF\n' > "$OFF_AGE"
for f in "$MY_AGE" "$RES_AGE" "$OFF_AGE"; do
    h="$(sha256_of "$f")"
    printf '%s  %s\n' "$h" "$(basename "$f")" > "${f}.sha256"
done
printf '{"backup_type":"mysql"}\n' > "${BDIR}/placement_management_docker_${TS}.manifest.json"
printf '{"backup_type":"resumes"}\n' > "${BDIR}/${PROJ}_resume_storage_${TS}.manifest.json"
printf '{"backup_type":"offer_letters"}\n' > "${BDIR}/${PROJ}_offer_letter_storage_${TS}.manifest.json"

ID_FILE="${TMP_ROOT}/identity.key"
printf 'AGE-SECRET-KEY-1MOCKTESTIDENTITYKEY0000000000000000000000000000000000\n' > "$ID_FILE"
chmod 600 "$ID_FILE"
ENV_FILE="${TMP_ROOT}/docker.env"
printf 'MYSQL_DATABASE=placement_management_docker\n' > "$ENV_FILE"

make_mock_children() {
    local sdir="$1"
    local fail_stage="${2:-none}"
    local call_log="$3"
    mkdir -p "$sdir"
    for name in restore-docker.sh restore-resumes.sh restore-offer-letters.sh; do
        cat > "${sdir}/${name}" <<EOF
#!/usr/bin/env bash
set -euo pipefail
printf '%s %s\n' "${name}" "\$*" >> "${call_log}"
if [[ "${fail_stage}" == "${name}_verify" && "\$*" != *"--apply"* ]]; then
    exit 8
fi
if [[ "${fail_stage}" == "${name}_apply" && "\$*" == *"--apply"* ]]; then
    exit 9
fi
exit 0
EOF
        chmod +x "${sdir}/${name}"
    done
}

make_mock_bin() {
    local bdir="$1"
    local scenario="${2:-ok}"
    local cmd_log="${3:-}"
    mkdir -p "$bdir"
    cat > "${bdir}/age" <<'EOF'
#!/usr/bin/env bash
exit 0
EOF
    chmod +x "${bdir}/age"
    cat > "${bdir}/docker" <<EOF
#!/usr/bin/env bash
set -euo pipefail
SCENARIO="${scenario}"
CMD_LOG="${cmd_log}"
[[ -n "\$CMD_LOG" ]] && printf '%s\n' "\$*" >> "\$CMD_LOG"
if [[ "\$1" == "compose" ]]; then
    echo "mock-mysql-id"
    exit 0
fi
if [[ "\$1" == "inspect" ]]; then
    echo "true healthy"
    exit 0
fi
if [[ "\$1" == "volume" && "\$2" == "ls" ]]; then
    [[ "\$SCENARIO" == "vol_exists" ]] && echo "placetrack_restore_test_res"
    exit 0
fi
if [[ "\$1" == "exec" ]]; then
    if [[ "\$*" == *"information_schema.schemata"* ]]; then
        [[ "\$SCENARIO" == "db_exists" ]] && echo "1" || echo "0"
        exit 0
    fi
    if [[ "\$*" == *".resumes "* ]]; then
        if [[ "\$SCENARIO" == "missing_resume" ]]; then
            printf '1\tstudent-1/a.pdf\n2\tstudent-2/missing.pdf\n'
        elif [[ "\$SCENARIO" == "trav_resume" ]]; then
            printf '9\t../evil.pdf\n'
        else
            printf '1\tstudent-1/a.pdf\n'
        fi
        exit 0
    fi
    if [[ "\$*" == *".offers "* ]]; then
        if [[ "\$SCENARIO" == "missing_offer" ]]; then
            printf '10\toffer-10/missing.pdf\n'
        else
            printf '10\toffer-10/o.pdf\n'
        fi
        exit 0
    fi
    exit 0
fi
if [[ "\$1" == "run" ]]; then
    if [[ "\$*" == *"_res:"* ]]; then
        if [[ "\$SCENARIO" == "orphan_resume" ]]; then
            printf 'f\tstudent-1/a.pdf\nf\tstudent-99/orphan.pdf\n'
        elif [[ "\$SCENARIO" == "symlink_vol" ]]; then
            printf 'f\tstudent-1/a.pdf\nl\tstudent-1/badlink.pdf\n'
        else
            printf 'f\tstudent-1/a.pdf\n'
        fi
        exit 0
    fi
    if [[ "\$*" == *"_off:"* ]]; then
        if [[ "\$SCENARIO" == "orphan_offer" ]]; then
            printf 'f\toffer-10/o.pdf\nf\toffer-88/orphan.pdf\n'
        else
            printf 'f\toffer-10/o.pdf\n'
        fi
        exit 0
    fi
    exit 0
fi
exit 1
EOF
    chmod +x "${bdir}/docker"
}

S_OK="${TMP_ROOT}/s_ok"
CALL_LOG_1="${TMP_ROOT}/calls_1.log"
make_mock_children "$S_OK" "none" "$CALL_LOG_1"
BIN_OK="${TMP_ROOT}/bin_ok"
DOCKER_LOG_1="${TMP_ROOT}/docker_1.log"
make_mock_bin "$BIN_OK" "ok" "$DOCKER_LOG_1"

# 1. Verify-only mode
OUT_V="$(PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --env-file "$ENV_FILE" 2>&1)"
assert_eq "1" "$(printf '%s' "$OUT_V" | grep -q 'restore=VERIFY_ONLY' && echo 1 || echo 0)" "verify-only mode succeeds"
assert_eq "0" "$([ -e "$DOCKER_LOG_1" ] && echo 1 || echo 0)" "verify-only does not call docker"
assert_eq "0" "$(printf '%s' "$OUT_V" | grep -E 'AGE-SECRET-KEY-' >/dev/null && echo 1 || echo 0)" "no secret leakage"

# 2. Coordinated full restore + consistency check + report
REPORT_OK="${TMP_ROOT}/report_ok.json"
OUT_A="$(PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --env-file "$ENV_FILE" \
    --target-db "placetrack_restore_test_db" --target-resume-volume "placetrack_restore_test_res" --target-offer-volume "placetrack_restore_test_off" \
    --apply --confirm-db "placetrack_restore_test_db" --confirm-resume-volume "placetrack_restore_test_res" --confirm-offer-volume "placetrack_restore_test_off" \
    --report-file "$REPORT_OK" 2>&1)"
assert_eq "1" "$(printf '%s' "$OUT_A" | grep -q 'restore=SUCCESS consistency=PASSED' && echo 1 || echo 0)" "full coordinated restore and consistency check pass"
assert_eq "1" "$(grep -q '"overall_status": "SUCCESS"' "$REPORT_OK" && echo 1 || echo 0)" "report records SUCCESS"
assert_eq "0" "$(grep -E 'compose restart|compose up|compose down|DROP DATABASE|volume rm' "$DOCKER_LOG_1" >/dev/null && echo 1 || echo 0)" "no backend restart or destructive commands"

# 3. Protected DBs, bad confirmation, timestamp mismatch, missing component
set +e
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --target-db "placement_management" >/dev/null 2>&1
rc_host=$?
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --target-db "placement_management_docker" >/dev/null 2>&1
rc_live=$?
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --target-db "placetrack_restore_test_db" --target-resume-volume "placetrack_restore_test_res" --target-offer-volume "placetrack_restore_test_off" --apply --confirm-db "wrong" --confirm-resume-volume "placetrack_restore_test_res" --confirm-offer-volume "placetrack_restore_test_off" >/dev/null 2>&1
rc_conf=$?
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --mysql-backup "$MY_AGE" --resume-backup "$RES_AGE" --offer-backup "${BDIR}/${PROJ}_offer_letter_storage_20261225T021500Z.tar.gz.age" >/dev/null 2>&1
rc_ts=$?
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --set-timestamp "20261224T000000Z" >/dev/null 2>&1
rc_miss=$?
set -e
assert_nonzero "$rc_host" "refuses host database placement_management"
assert_nonzero "$rc_live" "refuses live application database placement_management_docker"
assert_nonzero "$rc_conf" "refuses mismatched confirmation"
assert_nonzero "$rc_ts" "rejects timestamp mismatch across components"
assert_nonzero "$rc_miss" "rejects missing backup set"

# 4. Child restore failures at every stage
for fstage in restore-docker.sh_verify restore-resumes.sh_verify restore-offer-letters.sh_verify restore-docker.sh_apply restore-resumes.sh_apply restore-offer-letters.sh_apply; do
    S_FAIL="${TMP_ROOT}/s_${fstage}"
    make_mock_children "$S_FAIL" "$fstage" "${TMP_ROOT}/c_${fstage}.log"
    set +e
    PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_FAIL" --backup-dir "$BDIR" --age-identity "$ID_FILE" --env-file "$ENV_FILE" \
        --target-db "placetrack_restore_test_db" --target-resume-volume "placetrack_restore_test_res" --target-offer-volume "placetrack_restore_test_off" \
        --apply --confirm-db "placetrack_restore_test_db" --confirm-resume-volume "placetrack_restore_test_res" --confirm-offer-volume "placetrack_restore_test_off" >/dev/null 2>&1
    rc_fs=$?
    set -e
    assert_nonzero "$rc_fs" "fails cleanly on child $fstage"
done

# 5. Pre-flight existing target refusal & consistency-check failure cases
for scen in db_exists vol_exists missing_resume missing_offer orphan_resume orphan_offer trav_resume symlink_vol; do
    BIN_S="${TMP_ROOT}/bin_${scen}"
    LOG_S="${TMP_ROOT}/log_${scen}.log"
    make_mock_bin "$BIN_S" "$scen" "$LOG_S"
    REP_S="${TMP_ROOT}/rep_${scen}.json"
    set +e
    PATH="${BIN_S}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" --env-file "$ENV_FILE" \
        --target-db "placetrack_restore_test_db" --target-resume-volume "placetrack_restore_test_res" --target-offer-volume "placetrack_restore_test_off" \
        --apply --confirm-db "placetrack_restore_test_db" --confirm-resume-volume "placetrack_restore_test_res" --confirm-offer-volume "placetrack_restore_test_off" \
        --report-file "$REP_S" >/dev/null 2>&1
    rc_s=$?
    set -e
    assert_nonzero "$rc_s" "fails on $scen"
    assert_eq "1" "$(grep -q '"overall_status": "FAILED"' "$REP_S" && echo 1 || echo 0)" "report marks FAILED for $scen"
    assert_eq "0" "$(grep -E 'DROP DATABASE|volume rm' "$LOG_S" 2>/dev/null && echo 1 || echo 0)" "never drops or deletes restored targets on $scen"
done

# 6. Shared lock collision & preservation
mkdir -p "${BDIR}/.placetrack-backup.lock"
printf '929292\n' > "${BDIR}/.placetrack-backup.lock/pid"
printf 'backup-all\n' > "${BDIR}/.placetrack-backup.lock/operation"
printf 'all-rest-tok\n' > "${BDIR}/.placetrack-backup.lock/token"
set +e
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "refuses restore-all while shared lock exists"
assert_eq "all-rest-tok" "$(cat "${BDIR}/.placetrack-backup.lock/token")" "preserves shared lock token"
rm -rf "${BDIR}/.placetrack-backup.lock"

# 7. Latest-set discovery requires all 9 non-symlink non-empty files (.age, .sha256, .manifest.json)
make_complete_set() {
    local dir="$1" ts="$2"
    local m="${dir}/placement_management_docker_${ts}.sql.gz.age"
    local r="${dir}/${PROJ}_resume_storage_${ts}.tar.gz.age"
    local o="${dir}/${PROJ}_offer_letter_storage_${ts}.tar.gz.age"
    printf 'DB-%s\n' "$ts" > "$m"
    printf 'RES-%s\n' "$ts" > "$r"
    printf 'OFF-%s\n' "$ts" > "$o"
    for f in "$m" "$r" "$o"; do
        printf '%s  %s\n' "$(sha256_of "$f")" "$(basename "$f")" > "${f}.sha256"
    done
    printf '{"backup_type":"mysql"}\n' > "${dir}/placement_management_docker_${ts}.manifest.json"
    printf '{"backup_type":"resumes"}\n' > "${dir}/${PROJ}_resume_storage_${ts}.manifest.json"
    printf '{"backup_type":"offer_letters"}\n' > "${dir}/${PROJ}_offer_letter_storage_${ts}.manifest.json"
}

# 7a. Newest set missing a manifest -> skips newest and selects older complete set
BDIR_MISS_MAN="${TMP_ROOT}/backups_miss_man"
mkdir -p "$BDIR_MISS_MAN" && chmod 700 "$BDIR_MISS_MAN"
make_complete_set "$BDIR_MISS_MAN" "20261226T010000Z"
make_complete_set "$BDIR_MISS_MAN" "20261226T020000Z"
rm -f "${BDIR_MISS_MAN}/${PROJ}_offer_letter_storage_20261226T020000Z.manifest.json"
REP_MM="${TMP_ROOT}/rep_miss_man.json"
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR_MISS_MAN" --age-identity "$ID_FILE" --report-file "$REP_MM" >/dev/null
assert_eq "0" "$?" "skips newest set missing manifest and verifies older complete set"
assert_eq "1" "$(grep -q '"matched_timestamp_utc": "20261226T010000Z"' "$REP_MM" && echo 1 || echo 0)" "selects older complete set when newest misses manifest"

# 7b. Newest set missing a checksum -> skips newest and selects older complete set
BDIR_MISS_SHA="${TMP_ROOT}/backups_miss_sha"
mkdir -p "$BDIR_MISS_SHA" && chmod 700 "$BDIR_MISS_SHA"
make_complete_set "$BDIR_MISS_SHA" "20261226T010000Z"
make_complete_set "$BDIR_MISS_SHA" "20261226T020000Z"
rm -f "${BDIR_MISS_SHA}/${PROJ}_resume_storage_20261226T020000Z.tar.gz.age.sha256"
REP_MS="${TMP_ROOT}/rep_miss_sha.json"
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR_MISS_SHA" --age-identity "$ID_FILE" --report-file "$REP_MS" >/dev/null
assert_eq "0" "$?" "skips newest set missing checksum and verifies older complete set"
assert_eq "1" "$(grep -q '"matched_timestamp_utc": "20261226T010000Z"' "$REP_MS" && echo 1 || echo 0)" "selects older complete set when newest misses checksum"

# 7c. No complete set available -> fails cleanly
BDIR_NONE="${TMP_ROOT}/backups_none"
mkdir -p "$BDIR_NONE" && chmod 700 "$BDIR_NONE"
make_complete_set "$BDIR_NONE" "20261226T020000Z"
rm -f "${BDIR_NONE}/placement_management_docker_20261226T020000Z.manifest.json"
set +e
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR_NONE" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_none=$?
set -e
assert_nonzero "$rc_none" "fails cleanly when no complete set is available"

# 7d. Symlinked manifest rejected -> fails cleanly when it is the only set
BDIR_SYM="${TMP_ROOT}/backups_sym_man"
mkdir -p "$BDIR_SYM" && chmod 700 "$BDIR_SYM"
make_complete_set "$BDIR_SYM" "20261226T020000Z"
printf '{"backup_type":"offer_letters"}\n' > "${TMP_ROOT}/external_manifest.json"
ln -sf "${TMP_ROOT}/external_manifest.json" "${BDIR_SYM}/${PROJ}_offer_letter_storage_20261226T020000Z.manifest.json"
set +e
PATH="${BIN_OK}:$PATH" bash "$ORCH_SCRIPT" --scripts-dir "$S_OK" --backup-dir "$BDIR_SYM" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_sym=$?
set -e
assert_nonzero "$rc_sym" "rejects symlinked manifest during latest-set discovery"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
