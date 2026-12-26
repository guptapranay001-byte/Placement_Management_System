#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
RESTORE_SCRIPT="${SCRIPT_DIR}/restore-resumes.sh"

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

# Build valid encrypted resume backup
BDIR="${TMP_ROOT}/backups"
mkdir -p "$BDIR"
chmod 700 "$BDIR"
TS="20261226T021000Z"
VOL_NAME="placement_management_system_hcl_resume_storage"
AGE_NAME="${VOL_NAME}_${TS}.tar.gz.age"
AGE_PATH="${BDIR}/${AGE_NAME}"
SHA_PATH="${AGE_PATH}.sha256"
MAN_PATH="${BDIR}/${VOL_NAME}_${TS}.manifest.json"

SRC_DIR="${TMP_ROOT}/src_ok"
mkdir -p "${SRC_DIR}/student-10"
printf '%%PDF-1.4 resume\n' > "${SRC_DIR}/student-10/resume-1.pdf"
COPYFILE_DISABLE=1 tar -czf "$AGE_PATH" -C "$SRC_DIR" .
HASH="$(sha256_of "$AGE_PATH")"
printf '%s  %s\n' "$HASH" "$AGE_NAME" > "$SHA_PATH"
cat > "$MAN_PATH" <<EOF
{
  "script_version": "1.1.0",
  "backup_type": "resume_volume",
  "timestamp_utc": "${TS}",
  "volume_name": "${VOL_NAME}",
  "backup_filename": "${AGE_NAME}",
  "sha256_checksum": "${HASH}",
  "encryption_format": "age"
}
EOF

# Build malicious/invalid tar.gz payloads via python3
build_evil_tar() {
    local out_gz="$1"
    local kind="$2"
    python3 - "$out_gz" "$kind" <<'PY'
import io, sys, tarfile
out_path, kind = sys.argv[1:3]
with tarfile.open(out_path, "w:gz") as tf:
    if kind == "abs":
        ti = tarfile.TarInfo("/etc/passwd")
        data = b"evil"
        ti.size = len(data)
        tf.addfile(ti, io.BytesIO(data))
    elif kind == "trav":
        ti = tarfile.TarInfo("student-1/../../evil.pdf")
        data = b"evil"
        ti.size = len(data)
        tf.addfile(ti, io.BytesIO(data))
    elif kind == "sym":
        ti = tarfile.TarInfo("student-1/link.pdf")
        ti.type = tarfile.SYMTYPE
        ti.linkname = "/etc/passwd"
        tf.addfile(ti)
    elif kind == "hard":
        ti = tarfile.TarInfo("student-1/hard.pdf")
        ti.type = tarfile.LNKTYPE
        ti.linkname = "/etc/passwd"
        tf.addfile(ti)
    elif kind == "bad_struct":
        ti = tarfile.TarInfo("unexpected/evil.txt")
        data = b"bad"
        ti.size = len(data)
        tf.addfile(ti, io.BytesIO(data))
PY
}

EVIL_ABS="${TMP_ROOT}/evil_abs.tar.gz"
EVIL_TRAV="${TMP_ROOT}/evil_trav.tar.gz"
EVIL_SYM="${TMP_ROOT}/evil_sym.tar.gz"
EVIL_HARD="${TMP_ROOT}/evil_hard.tar.gz"
EVIL_STRUCT="${TMP_ROOT}/evil_struct.tar.gz"
build_evil_tar "$EVIL_ABS" "abs"
build_evil_tar "$EVIL_TRAV" "trav"
build_evil_tar "$EVIL_SYM" "sym"
build_evil_tar "$EVIL_HARD" "hard"
build_evil_tar "$EVIL_STRUCT" "bad_struct"

ID_FILE="${TMP_ROOT}/identity.key"
printf 'AGE-SECRET-KEY-1MOCKTESTIDENTITYKEY0000000000000000000000000000000000\n' > "$ID_FILE"
chmod 600 "$ID_FILE"

make_mock_age() {
    local bin_dir="$1"
    local mode="${2:-success}"
    mkdir -p "$bin_dir"
    cat > "${bin_dir}/age" <<EOF
#!/usr/bin/env bash
set -euo pipefail
MODE="${mode}"
case "\$MODE" in
    decrypt_fail) echo "age: mock decrypt error" >&2; exit 4 ;;
    corrupt_gzip) printf 'NOT-GZIP'; exit 0 ;;
    invalid_tar) printf 'not-a-tar' | gzip -9; exit 0 ;;
    evil_abs) cat "${EVIL_ABS}"; exit 0 ;;
    evil_trav) cat "${EVIL_TRAV}"; exit 0 ;;
    evil_sym) cat "${EVIL_SYM}"; exit 0 ;;
    evil_hard) cat "${EVIL_HARD}"; exit 0 ;;
    evil_struct) cat "${EVIL_STRUCT}"; exit 0 ;;
    *) cat "\${4}" ;;
esac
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
if [[ "\$1" == "image" && "\$2" == "inspect" ]]; then
    [[ "\$MODE" == "no_image" ]] && exit 1
    exit 0
fi
if [[ "\$1" == "volume" && "\$2" == "ls" ]]; then
    [[ "\$MODE" == "vol_exists" ]] && echo "placetrack_restore_test_vol"
    exit 0
fi
if [[ "\$1" == "volume" && "\$2" == "create" ]]; then
    echo "created"
    exit 0
fi
if [[ "\$1" == "run" ]]; then
    if [[ "\$*" == *"id -u"* ]]; then
        [[ "\$MODE" == "uid_fail" ]] && exit 7
        echo "100:101"
        exit 0
    fi
    if [[ "\$*" == *"tar -xzf"* ]]; then
        cat >/dev/null
        [[ "\$MODE" == "extract_fail" ]] && exit 5
        exit 0
    fi
    if [[ "\$*" == *"chown -R"* ]]; then
        [[ "\$MODE" == "chown_fail" ]] && exit 6
        exit 0
    fi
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

# 1. Verify-only mode
OUT_V="$(PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" 2>&1)"
assert_eq "1" "$(printf '%s' "$OUT_V" | grep -q 'verify=PASSED restore=VERIFY_ONLY' && echo 1 || echo 0)" "verify-only mode passes"
assert_eq "0" "$([ -e "$CMD_LOG" ] && echo 1 || echo 0)" "verify-only mode does not call docker"
assert_eq "0" "$(find "$BDIR" -name '*.tar.gz' -o -name '*.tar' | wc -l | tr -d ' ')" "no plaintext archive on disk"
assert_eq "0" "$(printf '%s' "$OUT_V" | grep -E 'AGE-SECRET-KEY-' >/dev/null && echo 1 || echo 0)" "no private key leakage"

# 2. Successful mock restore with UID/GID 100:101, --pull=never, --network none, no source writes
OUT_A="$(PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-volume "placetrack_restore_test_vol" --apply --confirm-restore "placetrack_restore_test_vol" 2>&1)"
assert_eq "1" "$(printf '%s' "$OUT_A" | grep -q 'owner=100:101 verify=PASSED restore=SUCCESS' && echo 1 || echo 0)" "mock restore succeeds with numeric UID:GID 100:101"
assert_eq "1" "$(grep -q -- '--pull=never' "$CMD_LOG" && grep -q -- '--network none' "$CMD_LOG" && echo 1 || echo 0)" "uses --pull=never and --network none"
assert_eq "1" "$(grep -q -- '--entrypoint sh' "$CMD_LOG" && echo 1 || echo 0)" "passes --entrypoint sh for UID:GID lookup"
assert_eq "0" "$(grep -q "${VOL_NAME}:/target:rw" "$CMD_LOG" && echo 1 || echo 0)" "never mounts live source volume read-write"
assert_eq "0" "$(grep -E 'volume rm|volume prune' "$CMD_LOG" >/dev/null && echo 1 || echo 0)" "executes no destructive volume commands"

# 3. Protected volumes & confirmation flags
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-volume "$VOL_NAME" >/dev/null 2>&1
rc_live=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-volume "placetrack_restore_test_x" --apply --confirm-restore "wrong" >/dev/null 2>&1
rc_conf=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-volume "placetrack_restore_test_x" --confirm-restore "placetrack_restore_test_x" 2>&1 | grep -q "VERIFY_ONLY"
rc_noapply=$?
set -e
assert_nonzero "$rc_live" "refuses live application volume"
assert_nonzero "$rc_conf" "refuses mismatched --confirm-restore"
assert_eq "0" "$rc_noapply" "without --apply defaults to VERIFY_ONLY even with --confirm-restore"

# 4. All verification failure & attack vectors
for amode in decrypt_fail corrupt_gzip invalid_tar evil_abs evil_trav evil_sym evil_hard evil_struct; do
    MOCK_A="${TMP_ROOT}/bin_${amode}"
    make_mock_age "$MOCK_A" "$amode"
    make_mock_docker "$MOCK_A" "success"
    set +e
    PATH="${MOCK_A}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" >/dev/null 2>&1
    rc_a=$?
    set -e
    assert_nonzero "$rc_a" "rejects $amode"
done

# Missing backup, missing manifest, manifest mismatch, checksum mismatch, missing identity
BDIR_BAD="${TMP_ROOT}/b_bad"
mkdir -p "$BDIR_BAD"
cp "$AGE_PATH" "$SHA_PATH" "$BDIR_BAD/"
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_BAD" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_no_man=$?
printf '{"encryption_format":"age","backup_type":"wrong","backup_filename":"x","timestamp_utc":"x","sha256_checksum":"x","volume_name":"x"}\n' > "${BDIR_BAD}/${VOL_NAME}_${TS}.manifest.json"
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_BAD" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_bad_man=$?
cp "$MAN_PATH" "$BDIR_BAD/"
printf '0000000000000000000000000000000000000000000000000000000000000000  %s\n' "$AGE_NAME" > "${BDIR_BAD}/${AGE_NAME}.sha256"
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR_BAD" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_bad_sha=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "${BDIR}/missing.tar.gz.age" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_miss_bak=$?
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "${TMP_ROOT}/no.key" >/dev/null 2>&1
rc_miss_id=$?
set -e
assert_nonzero "$rc_no_man" "fails on missing manifest"
assert_nonzero "$rc_bad_man" "fails on manifest mismatch"
assert_nonzero "$rc_bad_sha" "fails on checksum mismatch"
assert_nonzero "$rc_miss_bak" "fails on missing backup"
assert_nonzero "$rc_miss_id" "fails on missing identity"

# 5. Docker apply failures (vol_exists, no_image, extract_fail, chown_fail) + lock collision
for dmode in vol_exists no_image uid_fail extract_fail chown_fail; do
    MOCK_D="${TMP_ROOT}/bin_${dmode}"
    LOG_D="${TMP_ROOT}/log_${dmode}.log"
    make_mock_age "$MOCK_D" "success"
    make_mock_docker "$MOCK_D" "$dmode" "$LOG_D"
    set +e
    PATH="${MOCK_D}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" --target-volume "placetrack_restore_test_vol" --apply --confirm-restore "placetrack_restore_test_vol" >/dev/null 2>&1
    rc_d=$?
    set -e
    assert_nonzero "$rc_d" "fails cleanly on Docker $dmode"
    assert_eq "0" "$(grep -q 'volume rm' "$LOG_D" 2>/dev/null && echo 1 || echo 0)" "preserves volume without deleting on $dmode"
done

mkdir -p "${BDIR}/.placetrack-backup.lock"
printf '313131\n' > "${BDIR}/.placetrack-backup.lock/pid"
printf 'backup-all\n' > "${BDIR}/.placetrack-backup.lock/operation"
printf 'resume-rest-tok\n' > "${BDIR}/.placetrack-backup.lock/token"
set +e
PATH="${MOCK_OK}:$PATH" bash "$RESTORE_SCRIPT" --backup-dir "$BDIR" --backup-file "$AGE_PATH" --age-identity "$ID_FILE" >/dev/null 2>&1
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "refuses restore while shared lock exists"
assert_eq "resume-rest-tok" "$(cat "${BDIR}/.placetrack-backup.lock/token")" "preserves shared lock token"
rm -rf "${BDIR}/.placetrack-backup.lock"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
