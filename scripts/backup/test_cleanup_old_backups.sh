#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd -P)"
CLEANUP_SCRIPT="${SCRIPT_DIR}/cleanup-old-backups.sh"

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

create_valid_bundle() {
    local dir="$1"
    local btype="$2"
    local ts="$3"
    local age_name=""
    local man_name=""
    if [[ "$btype" == "mysql" ]]; then
        age_name="placement_management_docker_${ts}.sql.gz.age"
        man_name="placement_management_docker_${ts}.manifest.json"
    elif [[ "$btype" == "resume_volume" ]]; then
        age_name="placement_management_system_hcl_resume_storage_${ts}.tar.gz.age"
        man_name="placement_management_system_hcl_resume_storage_${ts}.manifest.json"
    else
        age_name="placement_management_system_hcl_offer_letter_storage_${ts}.tar.gz.age"
        man_name="placement_management_system_hcl_offer_letter_storage_${ts}.manifest.json"
    fi
    printf 'CIPHERTEXT-%s-%s\n' "$btype" "$ts" > "${dir}/${age_name}"
    local h
    h="$(sha256_of "${dir}/${age_name}")"
    printf '%s  %s\n' "$h" "$age_name" > "${dir}/${age_name}.sha256"
    cat > "${dir}/${man_name}" <<EOF
{
  "backup_type": "${btype}",
  "backup_filename": "${age_name}",
  "encryption_format": "age",
  "sha256_checksum": "${h}"
}
EOF
}

# Build synthetic retention dataset (with keep-daily=2, keep-weekly=2, keep-monthly=2 for fast deterministic testing)
# Month 2026-12: 20261225 (W52), 20261224 (W52), 20261218 (W51 - same month, diff week), 20261201 (W49 - prunable!)
# Month 2026-11: 20261115 (kept as monthly #2)
# Month 2026-10: 20261015 (prunable - 3rd month!)
BDIR="${TMP_ROOT}/backups_retention"
mkdir -p "$BDIR"

for ts in 20261225T020000Z 20261224T020000Z 20261218T020000Z 20261201T020000Z 20261115T020000Z 20261015T020000Z; do
    create_valid_bundle "$BDIR" "mysql" "$ts"
    create_valid_bundle "$BDIR" "resume_volume" "$ts"
    create_valid_bundle "$BDIR" "offer_letter_volume" "$ts"
done

# Protected edge-case artifacts that must NEVER be deleted:
# 1. Incomplete bundle (missing manifest)
printf 'INCOMPLETE\n' > "${BDIR}/placement_management_docker_20250101T020000Z.sql.gz.age"
printf '%s  placement_management_docker_20250101T020000Z.sql.gz.age\n' "$(sha256_of "${BDIR}/placement_management_docker_20250101T020000Z.sql.gz.age")" > "${BDIR}/placement_management_docker_20250101T020000Z.sql.gz.age.sha256"

# 2. Checksum mismatch bundle
create_valid_bundle "$BDIR" "mysql" "20250102T020000Z"
printf '0000000000000000000000000000000000000000000000000000000000000000  placement_management_docker_20250102T020000Z.sql.gz.age\n' > "${BDIR}/placement_management_docker_20250102T020000Z.sql.gz.age.sha256"

# 3. Manifest mismatch bundle
create_valid_bundle "$BDIR" "mysql" "20250103T020000Z"
printf '{"backup_type":"wrong","backup_filename":"other.age","encryption_format":"age","sha256_checksum":"bad"}\n' > "${BDIR}/placement_management_docker_20250103T020000Z.manifest.json"

# 4. Plaintext legacy archives
printf 'PLAINTEXT-DB\n' > "${BDIR}/placement_management_docker_20250104T020000Z.sql.gz"
printf 'PLAINTEXT-TAR\n' > "${BDIR}/placement_management_system_hcl_resume_storage_20250104T020000Z.tar.gz"

# 5. Unknown / unrelated file
printf 'UNKNOWN\n' > "${BDIR}/operator-notes.txt"

# 6. Symlinked .age, .sha256, and .manifest.json inside backup dir
ln -s "${BDIR}/operator-notes.txt" "${BDIR}/placement_management_docker_20250105T020000Z.sql.gz.age"

create_valid_bundle "$BDIR" "mysql" "20250106T020000Z"
rm -f "${BDIR}/placement_management_docker_20250106T020000Z.sql.gz.age.sha256"
ln -s "${BDIR}/operator-notes.txt" "${BDIR}/placement_management_docker_20250106T020000Z.sql.gz.age.sha256"

create_valid_bundle "$BDIR" "mysql" "20250107T020000Z"
rm -f "${BDIR}/placement_management_docker_20250107T020000Z.manifest.json"
ln -s "${BDIR}/operator-notes.txt" "${BDIR}/placement_management_docker_20250107T020000Z.manifest.json"

# Test 1: Dry-run preserves everything and logs proposed deletions
DRY_OUT="$(bash "$CLEANUP_SCRIPT" --backup-dir "$BDIR" --keep-daily 2 --keep-weekly 2 --keep-monthly 2 2>&1)"
assert_eq "1" "$([ -f "${BDIR}/placement_management_docker_20261201T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "dry-run preserves prunable 20261201 backup"
assert_eq "1" "$([ -f "${BDIR}/placement_management_docker_20261015T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "dry-run preserves prunable 20261015 backup"
assert_eq "1" "$(printf '%s' "$DRY_OUT" | grep -q 'DRY-RUN PRUNE' && echo 1 || echo 0)" "dry-run logs proposed prune actions"

# Test 2: --apply prunes ONLY 20261201 and 20261015 across all 3 types, preserving daily/weekly/monthly + edge cases
APPLY_OUT="$(bash "$CLEANUP_SCRIPT" --backup-dir "$BDIR" --keep-daily 2 --keep-weekly 2 --keep-monthly 2 --apply 2>&1)"
for bprefix in placement_management_docker placement_management_system_hcl_resume_storage placement_management_system_hcl_offer_letter_storage; do
    ext="tar.gz.age"
    [[ "$bprefix" == "placement_management_docker" ]] && ext="sql.gz.age"
    assert_eq "1" "$([ -f "${BDIR}/${bprefix}_20261225T020000Z.${ext}" ] && echo 1 || echo 0)" "keeps daily #1 (${bprefix})"
    assert_eq "1" "$([ -f "${BDIR}/${bprefix}_20261224T020000Z.${ext}" ] && echo 1 || echo 0)" "keeps daily #2 (${bprefix})"
    assert_eq "1" "$([ -f "${BDIR}/${bprefix}_20261218T020000Z.${ext}" ] && echo 1 || echo 0)" "keeps weekly #2 (${bprefix})"
    assert_eq "1" "$([ -f "${BDIR}/${bprefix}_20261115T020000Z.${ext}" ] && echo 1 || echo 0)" "keeps monthly #2 (${bprefix})"
    assert_eq "0" "$([ -e "${BDIR}/${bprefix}_20261201T020000Z.${ext}" ] && echo 1 || echo 0)" "prunes older non-weekly/monthly (${bprefix} 20261201)"
    assert_eq "0" "$([ -e "${BDIR}/${bprefix}_20261015T020000Z.${ext}" ] && echo 1 || echo 0)" "prunes expired monthly (${bprefix} 20261015)"
done

assert_eq "1" "$([ -f "${BDIR}/placement_management_docker_20250101T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "preserves incomplete backup set"
assert_eq "1" "$([ -f "${BDIR}/placement_management_docker_20250102T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "preserves checksum-mismatch backup set"
assert_eq "1" "$([ -f "${BDIR}/placement_management_docker_20250103T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "preserves manifest-mismatch backup set"
assert_eq "1" "$([ -f "${BDIR}/placement_management_docker_20250104T020000Z.sql.gz" ] && echo 1 || echo 0)" "preserves plaintext .sql.gz file"
assert_eq "1" "$([ -f "${BDIR}/placement_management_system_hcl_resume_storage_20250104T020000Z.tar.gz" ] && echo 1 || echo 0)" "preserves plaintext .tar.gz file"
assert_eq "1" "$([ -f "${BDIR}/operator-notes.txt" ] && echo 1 || echo 0)" "preserves unknown file"
assert_eq "1" "$([ -L "${BDIR}/placement_management_docker_20250105T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "preserves symlinked .age without following"
assert_eq "1" "$([ -L "${BDIR}/placement_management_docker_20250106T020000Z.sql.gz.age.sha256" ] && echo 1 || echo 0)" "preserves symlinked .sha256 without following"
assert_eq "1" "$([ -L "${BDIR}/placement_management_docker_20250107T020000Z.manifest.json" ] && echo 1 || echo 0)" "preserves symlinked .manifest.json without following"
assert_eq "0" "$(printf '%s' "$APPLY_OUT" | grep -E 'AGE-SECRET-KEY-|MYSQL_PASSWORD|password=' >/dev/null && echo 1 || echo 0)" "cleanup output contains no secrets"

# Test 3: Path safety & lock collision
SYM_DIR="${TMP_ROOT}/sym_backups"
ln -s "$BDIR" "$SYM_DIR"
set +e
bash "$CLEANUP_SCRIPT" --backup-dir "${REPO_ROOT}/scripts/backup" >/dev/null 2>&1
rc_repo=$?
bash "$CLEANUP_SCRIPT" --backup-dir "${TMP_ROOT}/a/../b" >/dev/null 2>&1
rc_trav=$?
bash "$CLEANUP_SCRIPT" --backup-dir "$SYM_DIR" >/dev/null 2>&1
rc_sym=$?
set -e
assert_nonzero "$rc_repo" "refuses repository-internal backup directory"
assert_nonzero "$rc_trav" "refuses '..' path traversal segments"
assert_nonzero "$rc_sym" "refuses symlinked backup directory"

mkdir -p "${BDIR}/.placetrack-backup.lock"
printf '616161\n' > "${BDIR}/.placetrack-backup.lock/pid"
printf 'backup-all\n' > "${BDIR}/.placetrack-backup.lock/operation"
printf 'backup-token-616\n' > "${BDIR}/.placetrack-backup.lock/token"
set +e
LOCK_ERR="$(bash "$CLEANUP_SCRIPT" --backup-dir "$BDIR" 2>&1 >/dev/null)"
rc_lock=$?
set -e
assert_nonzero "$rc_lock" "prevents cleanup while backup holds shared lock"
assert_eq "1" "$(printf '%s' "$LOCK_ERR" | grep -q 'pid=616161' && printf '%s' "$LOCK_ERR" | grep -q 'op=backup-all' && echo 1 || echo 0)" "reports lock PID and operation"
assert_eq "backup-token-616" "$(cat "${BDIR}/.placetrack-backup.lock/token")" "preserves existing lock token on refusal"
rm -rf "${BDIR}/.placetrack-backup.lock"

# Test 4: Multiple backups on the same UTC day (retain newest) & ISO week/year transition (2025-12-29 vs 2026-01-01 both in 2026-W01)
BDIR_EDGE="${TMP_ROOT}/backups_edge"
mkdir -p "$BDIR_EDGE"
create_valid_bundle "$BDIR_EDGE" "mysql" "20260101T080000Z" # Thu 2026-01-01 (2026-W01, 2026-01) -> daily #1, weekly #1, monthly #1
create_valid_bundle "$BDIR_EDGE" "mysql" "20260101T020000Z" # earlier same day -> pruned
create_valid_bundle "$BDIR_EDGE" "mysql" "20251229T020000Z" # Mon 2025-12-29 (also 2026-W01! month 2025-12 -> kept as monthly #2)
create_valid_bundle "$BDIR_EDGE" "mysql" "20251222T020000Z" # Mon 2025-12-22 (2025-W52 -> kept as weekly #2)
bash "$CLEANUP_SCRIPT" --backup-dir "$BDIR_EDGE" --keep-daily 1 --keep-weekly 2 --keep-monthly 2 --apply >/dev/null
assert_eq "1" "$([ -f "${BDIR_EDGE}/placement_management_docker_20260101T080000Z.sql.gz.age" ] && echo 1 || echo 0)" "keeps newest backup on same UTC day"
assert_eq "0" "$([ -e "${BDIR_EDGE}/placement_management_docker_20260101T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "prunes earlier same-day backup"
assert_eq "1" "$([ -f "${BDIR_EDGE}/placement_management_docker_20251229T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "handles ISO week/year boundary (2025-12-29 in 2026-W01, kept as 2025-12 monthly)"
assert_eq "1" "$([ -f "${BDIR_EDGE}/placement_management_docker_20251222T020000Z.sql.gz.age" ] && echo 1 || echo 0)" "keeps prior ISO week 2025-W52 across year boundary"

printf '\nSummary: %d passed, %d failed\n' "$PASS_COUNT" "$FAIL_COUNT"
[[ "$FAIL_COUNT" -eq 0 ]]
