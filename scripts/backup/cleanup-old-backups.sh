#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.0.0"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"
BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
APPLY_MODE=0
KEEP_DAILY="${PLACETRACK_RETENTION_DAILY:-7}"
KEEP_WEEKLY="${PLACETRACK_RETENTION_WEEKLY:-4}"
KEEP_MONTHLY="${PLACETRACK_RETENTION_MONTHLY:-12}"

usage() {
    cat <<EOF
PlaceTrack Encrypted Backup Retention Cleanup (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-dir DIR    Backup directory outside the Git repo (default: ${DEFAULT_BACKUP_DIR})
  --keep-daily N      Daily backup sets to keep per type (default: 7)
  --keep-weekly N     Weekly backup sets to keep per type (default: 4)
  --keep-monthly N    Monthly backup sets to keep per type (default: 12)
  --apply             Actually delete pruned backup sets (default: dry-run only)
  -h, --help          Show this help message

Safety:
  Dry-run by default. Only prunes verified, complete encrypted (.age + .sha256 + .manifest.json) sets.
  Never deletes plaintext .sql.gz/.tar.gz files, incomplete sets, symlinks, or unknown files.
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --backup-dir)
            [[ $# -ge 2 ]] || { log_err "--backup-dir requires a value"; exit 2; }
            BACKUP_DIR="$2"
            shift 2
            ;;
        --keep-daily)
            [[ $# -ge 2 ]] || { log_err "--keep-daily requires a value"; exit 2; }
            KEEP_DAILY="$2"
            shift 2
            ;;
        --keep-weekly)
            [[ $# -ge 2 ]] || { log_err "--keep-weekly requires a value"; exit 2; }
            KEEP_WEEKLY="$2"
            shift 2
            ;;
        --keep-monthly)
            [[ $# -ge 2 ]] || { log_err "--keep-monthly requires a value"; exit 2; }
            KEEP_MONTHLY="$2"
            shift 2
            ;;
        --apply)
            APPLY_MODE=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            log_err "Unknown argument: $1"
            usage >&2
            exit 2
            ;;
    esac
done

for num in "$KEEP_DAILY" "$KEEP_WEEKLY" "$KEEP_MONTHLY"; do
    if [[ ! "$num" =~ ^[0-9]+$ ]] || [[ "$num" -lt 1 ]]; then
        log_err "Retention counts must be positive integers (got '$num')."
        exit 2
    fi
done

if ! command -v python3 >/dev/null 2>&1; then
    log_err "python3 is required for deterministic retention classification."
    exit 1
fi

backup_init_sha256_mode

# Validate destination exists, is not a symlink, has no '..', and is outside Git repo
if [[ "$BACKUP_DIR" =~ (^|/)\.\.(/|$) ]]; then
    log_err "Refusing backup directory containing '..' path segments: $BACKUP_DIR"
    exit 1
fi

if [[ -L "$BACKUP_DIR" ]]; then
    log_err "Refusing symlinked backup directory: $BACKUP_DIR"
    exit 1
fi

if [[ ! -d "$BACKUP_DIR" ]]; then
    log_err "Backup directory does not exist: $BACKUP_DIR"
    exit 1
fi

REPO_ROOT="$(git -C "$SCRIPT_DIR" rev-parse --show-toplevel 2>/dev/null || (cd "$SCRIPT_DIR/../.." && pwd -P))"
REPO_ROOT_REAL="$(cd "$REPO_ROOT" && pwd -P)"
BACKUP_DIR_REAL="$(cd "$BACKUP_DIR" && pwd -P)"

case "$BACKUP_DIR_REAL" in
    "$REPO_ROOT_REAL"|"$REPO_ROOT_REAL"/*)
        log_err "Refusing to operate inside the Git repository ($REPO_ROOT_REAL)."
        exit 1
        ;;
esac

# Acquire shared atomic lock
VALID_SETS_FILE="$(mktemp)"
cleanup_with_tmp() {
    local exit_code=$?
    rm -f "$VALID_SETS_FILE"
    backup_release_shared_lock
    exit "$exit_code"
}
trap cleanup_with_tmp EXIT INT TERM

backup_acquire_shared_lock "$BACKUP_DIR_REAL" "cleanup"

verify_sha_file() {
    local sha_base="$1"
    if [[ "$SHA256_MODE" == "sha256sum" ]]; then
        (cd "$BACKUP_DIR_REAL" && sha256sum -c "$sha_base" >/dev/null 2>&1)
    else
        (cd "$BACKUP_DIR_REAL" && shasum -a 256 -c "$sha_base" >/dev/null 2>&1)
    fi
}

shopt -s nullglob
for entry in "${BACKUP_DIR_REAL}"/*.age; do
    base="$(basename "$entry")"

    # Skip symlinks safely
    if [[ -L "$entry" ]]; then
        log_info "PRESERVED (symlink skipped): $base"
        continue
    fi

    btype=""
    ts=""
    manifest_base=""
    if [[ "$base" =~ ^placement_management_docker_([0-9]{8}T[0-9]{6}Z)\.sql\.gz\.age$ ]]; then
        btype="mysql"
        ts="${BASH_REMATCH[1]}"
        manifest_base="${base%.sql.gz.age}.manifest.json"
    elif [[ "$base" =~ ^[a-zA-Z0-9._-]+_resume_storage_([0-9]{8}T[0-9]{6}Z)\.tar\.gz\.age$ ]]; then
        btype="resume_volume"
        ts="${BASH_REMATCH[1]}"
        manifest_base="${base%.tar.gz.age}.manifest.json"
    elif [[ "$base" =~ ^[a-zA-Z0-9._-]+_offer_letter_storage_([0-9]{8}T[0-9]{6}Z)\.tar\.gz\.age$ ]]; then
        btype="offer_letter_volume"
        ts="${BASH_REMATCH[1]}"
        manifest_base="${base%.tar.gz.age}.manifest.json"
    else
        log_info "PRESERVED (unrecognized .age filename): $base"
        continue
    fi

    sha_path="${BACKUP_DIR_REAL}/${base}.sha256"
    manifest_path="${BACKUP_DIR_REAL}/${manifest_base}"

    if [[ -L "$sha_path" || -L "$manifest_path" ]]; then
        log_info "PRESERVED (symlink in bundle): $base"
        continue
    fi

    if [[ ! -f "$entry" || ! -s "$entry" || ! -f "$sha_path" || ! -s "$sha_path" || ! -f "$manifest_path" || ! -s "$manifest_path" ]]; then
        log_info "PRESERVED (incomplete backup set): $base"
        continue
    fi

    if ! verify_sha_file "${base}.sha256"; then
        log_info "PRESERVED (checksum mismatch): $base"
        continue
    fi

    sha_hash="$(awk '{print $1}' "$sha_path")"
    if ! python3 - "$manifest_path" "$btype" "$base" "$sha_hash" <<'PY'
import json, sys
mpath, btype, bname, shahash = sys.argv[1:5]
with open(mpath, "r", encoding="utf-8") as f:
    data = json.load(f)
assert data.get("encryption_format") == "age"
assert data.get("backup_type") == btype
assert data.get("backup_filename") == bname
assert data.get("sha256_checksum") == shahash
PY
    then
        log_info "PRESERVED (manifest mismatch): $base"
        continue
    fi

    printf '%s|%s|%s|%s|%s\n' "$btype" "$ts" "$base" "${base}.sha256" "$manifest_base" >> "$VALID_SETS_FILE"
done
shopt -u nullglob

# Classify valid sets per backup type into daily (7), weekly (4), monthly (12)
PLAN_FILE="$(python3 - "$VALID_SETS_FILE" "$KEEP_DAILY" "$KEEP_WEEKLY" "$KEEP_MONTHLY" <<'PY'
import sys
from datetime import datetime

valid_path = sys.argv[1]
keep_daily = int(sys.argv[2])
keep_weekly = int(sys.argv[3])
keep_monthly = int(sys.argv[4])

rows_by_type = {}
with open(valid_path, "r", encoding="utf-8") as f:
    for line in f:
        line = line.strip()
        if not line:
            continue
        btype, ts, age_f, sha_f, man_f = line.split("|")
        dt = datetime.strptime(ts, "%Y%m%dT%H%M%SZ")
        day_key = dt.strftime("%Y-%m-%d")
        iso_year, iso_week, _ = dt.isocalendar()
        week_key = f"{iso_year:04d}-W{iso_week:02d}"
        month_key = dt.strftime("%Y-%m")
        rows_by_type.setdefault(btype, []).append((ts, day_key, week_key, month_key, age_f, sha_f, man_f))

for btype, items in sorted(rows_by_type.items()):
    items.sort(key=lambda x: x[0], reverse=True)
    keep_names = set()

    # Keep newest per day for latest keep_daily days
    seen_days = set()
    for item in items:
        if item[1] not in seen_days:
            seen_days.add(item[1])
            keep_names.add(item[4])
            if len(seen_days) >= keep_daily:
                break

    # Keep newest per ISO week for latest keep_weekly weeks
    seen_weeks = set()
    for item in items:
        if item[2] not in seen_weeks:
            seen_weeks.add(item[2])
            keep_names.add(item[4])
            if len(seen_weeks) >= keep_weekly:
                break

    # Keep newest per month for latest keep_monthly months
    seen_months = set()
    for item in items:
        if item[3] not in seen_months:
            seen_months.add(item[3])
            keep_names.add(item[4])
            if len(seen_months) >= keep_monthly:
                break

    for item in items:
        action = "KEEP" if item[4] in keep_names else "PRUNE"
        print(f"{action}|{btype}|{item[0]}|{item[4]}|{item[5]}|{item[6]}")
PY
)"

KEEP_COUNT=0
PRUNE_COUNT=0
DELETED_COUNT=0
PARTIAL_DELETE_FAILURES=0

delete_verified_file() {
    local fname="$1"
    local target="${BACKUP_DIR_REAL}/${fname}"
    if [[ -f "$target" && ! -L "$target" && "$(dirname "$target")" == "$BACKUP_DIR_REAL" ]]; then
        rm -f -- "$target" 2>/dev/null || return 1
        [[ ! -e "$target" ]] || return 1
        return 0
    fi
    return 1
}

while IFS='|' read -r action btype ts age_f sha_f man_f; do
    [[ -z "$action" ]] && continue
    if [[ "$action" == "KEEP" ]]; then
        KEEP_COUNT=$((KEEP_COUNT + 1))
        continue
    fi
    PRUNE_COUNT=$((PRUNE_COUNT + 1))
    if [[ "$APPLY_MODE" -eq 0 ]]; then
        log_info "DRY-RUN PRUNE (${btype}, ${ts}): $age_f, $sha_f, $man_f"
    else
        if ! delete_verified_file "$age_f"; then
            log_err "FAILED DELETION (${btype}, ${ts}): could not delete primary encrypted artifact $age_f; companion files preserved ($sha_f, $man_f)."
            PARTIAL_DELETE_FAILURES=$((PARTIAL_DELETE_FAILURES + 1))
            continue
        fi
        local_remaining=""
        delete_verified_file "$sha_f" || local_remaining="${sha_f}"
        delete_verified_file "$man_f" || local_remaining="${local_remaining:+${local_remaining}, }${man_f}"
        if [[ -n "$local_remaining" ]]; then
            log_err "INCOMPLETE DELETION (${btype}, ${ts}): deleted $age_f, remaining orphaned companion(s): $local_remaining"
            PARTIAL_DELETE_FAILURES=$((PARTIAL_DELETE_FAILURES + 1))
        else
            DELETED_COUNT=$((DELETED_COUNT + 1))
            log_info "DELETED (${btype}, ${ts}): $age_f, $sha_f, $man_f"
        fi
    fi
done <<< "$PLAN_FILE"

if [[ "$APPLY_MODE" -eq 0 ]]; then
    log_info "Dry-run complete: kept=${KEEP_COUNT} sets, eligible_for_prune=${PRUNE_COUNT} sets (no files deleted)."
elif [[ "$PARTIAL_DELETE_FAILURES" -gt 0 ]]; then
    log_err "Retention apply finished with errors: kept=${KEEP_COUNT} sets, deleted=${DELETED_COUNT} sets, incomplete_or_failed=${PARTIAL_DELETE_FAILURES}."
    exit 1
else
    log_info "Retention apply complete: kept=${KEEP_COUNT} sets, deleted=${DELETED_COUNT} sets."
fi
