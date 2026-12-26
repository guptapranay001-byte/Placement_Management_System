#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.0.0"
DEFAULT_PROJECT_NAME="placement_management_system_hcl"
DEFAULT_VOLUME_KEY="offer_letter_storage"
EXPECTED_BACKUP_TYPE="offer_letter_volume"
EXPECTED_PREFIX="offer-"
DEFAULT_HELPER_IMAGE="alpine"
DEFAULT_BACKEND_IMAGE="placement_management_system_hcl-backend"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"

BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
BACKUP_FILE=""
AGE_IDENTITY="${PLACETRACK_AGE_IDENTITY_FILE:-}"
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-$DEFAULT_PROJECT_NAME}"
VOLUME_KEY="${PLACETRACK_OFFER_LETTER_VOLUME_KEY:-$DEFAULT_VOLUME_KEY}"
HELPER_IMAGE="${PLACETRACK_HELPER_IMAGE:-$DEFAULT_HELPER_IMAGE}"
BACKEND_IMAGE="${PLACETRACK_BACKEND_IMAGE:-$DEFAULT_BACKEND_IMAGE}"
OWNER_UID_GID="${PLACETRACK_RESTORE_OWNER_UID_GID:-}"
TARGET_VOL=""
APPLY_MODE=0
CONFIRM_RESTORE=""

usage() {
    cat <<EOF
PlaceTrack Isolated Docker Offer-Letter Volume Restore & Verification Script (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-file FILE        Encrypted offer-letter archive (.tar.gz.age)
                            (if omitted, selects latest valid archive in --backup-dir)
  --backup-dir DIR          Backup directory outside the Git repo
                            (default: ${DEFAULT_BACKUP_DIR})
  --age-identity FILE       Operator age private identity file (mode 600 or 400)
  --target-volume NAME      New isolated Docker volume name
                            (default: ${DEFAULT_PROJECT_NAME}_offer_letter_storage_restored_<UTC>)
  --apply                   Execute restore into --target-volume (default: verify-only)
  --confirm-restore NAME    Required with --apply; must match --target-volume exactly
  --project-name NAME       Docker Compose project name (default: ${DEFAULT_PROJECT_NAME})
  --volume-key KEY          Source Compose volume key (default: ${DEFAULT_VOLUME_KEY})
  --helper-image IMG        Locally available helper image (default: ${DEFAULT_HELPER_IMAGE})
  --backend-image IMG       Locally available backend image for placetrack UID/GID lookup
                            (default: ${DEFAULT_BACKEND_IMAGE})
  --owner-uid-gid UID:GID   Explicit numeric UID:GID override (otherwise queried from backend image)
  -h, --help                Show this help message
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --backup-file) [[ $# -ge 2 ]] || { log_err "--backup-file requires a value"; exit 2; }; BACKUP_FILE="$2"; shift 2 ;;
        --backup-dir) [[ $# -ge 2 ]] || { log_err "--backup-dir requires a value"; exit 2; }; BACKUP_DIR="$2"; shift 2 ;;
        --age-identity) [[ $# -ge 2 ]] || { log_err "--age-identity requires a value"; exit 2; }; AGE_IDENTITY="$2"; shift 2 ;;
        --target-volume) [[ $# -ge 2 ]] || { log_err "--target-volume requires a value"; exit 2; }; TARGET_VOL="$2"; shift 2 ;;
        --apply) APPLY_MODE=1; shift ;;
        --confirm-restore) [[ $# -ge 2 ]] || { log_err "--confirm-restore requires a value"; exit 2; }; CONFIRM_RESTORE="$2"; shift 2 ;;
        --project-name) [[ $# -ge 2 ]] || { log_err "--project-name requires a value"; exit 2; }; PROJECT_NAME="$2"; shift 2 ;;
        --volume-key) [[ $# -ge 2 ]] || { log_err "--volume-key requires a value"; exit 2; }; VOLUME_KEY="$2"; shift 2 ;;
        --helper-image) [[ $# -ge 2 ]] || { log_err "--helper-image requires a value"; exit 2; }; HELPER_IMAGE="$2"; shift 2 ;;
        --backend-image) [[ $# -ge 2 ]] || { log_err "--backend-image requires a value"; exit 2; }; BACKEND_IMAGE="$2"; shift 2 ;;
        --owner-uid-gid) [[ $# -ge 2 ]] || { log_err "--owner-uid-gid requires a value"; exit 2; }; OWNER_UID_GID="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) log_err "Unknown argument: $1"; usage >&2; exit 2 ;;
    esac
done

umask 077

for val_name in "$PROJECT_NAME" "$VOLUME_KEY"; do
    if [[ ! "$val_name" =~ ^[a-zA-Z0-9._-]+$ ]]; then
        log_err "Invalid identifier '$val_name'."
        exit 2
    fi
done

for img in "$HELPER_IMAGE" "$BACKEND_IMAGE"; do
    if [[ ! "$img" =~ ^[a-zA-Z0-9._:/-]+$ ]]; then
        log_err "Invalid image name '$img'."
        exit 2
    fi
done

if [[ -n "$OWNER_UID_GID" && ! "$OWNER_UID_GID" =~ ^[0-9]+:[0-9]+$ ]]; then
    log_err "Invalid --owner-uid-gid '$OWNER_UID_GID' (expected numeric UID:GID)."
    exit 2
fi

if [[ -z "$TARGET_VOL" ]]; then
    TARGET_VOL="${PROJECT_NAME}_${VOLUME_KEY}_restored_$(date -u +%Y%m%dT%H%M%SZ)"
fi

if [[ ! "$TARGET_VOL" =~ ^[a-zA-Z0-9][a-zA-Z0-9_.-]{1,127}$ ]]; then
    log_err "Invalid target volume name '$TARGET_VOL'."
    exit 2
fi

case "$TARGET_VOL" in
    "${PROJECT_NAME}_resume_storage"|"${PROJECT_NAME}_offer_letter_storage"|"${PROJECT_NAME}_mysql_data"|resume_storage|offer_letter_storage|mysql_data)
        log_err "Refusing protected live volume '$TARGET_VOL'."
        exit 1
        ;;
esac

if [[ "$APPLY_MODE" -eq 1 && "$CONFIRM_RESTORE" != "$TARGET_VOL" ]]; then
    log_err "--apply requires --confirm-restore '$TARGET_VOL' (got '${CONFIRM_RESTORE:-<empty>}')."
    exit 2
fi

for tool in age gzip tar python3; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        log_err "$tool CLI is not available in PATH."
        exit 1
    fi
done
backup_init_sha256_mode

# Validate age identity file without printing contents
if [[ -z "$AGE_IDENTITY" ]]; then
    log_err "No age identity file specified (set --age-identity or PLACETRACK_AGE_IDENTITY_FILE)."
    exit 1
fi
if [[ -L "$AGE_IDENTITY" || ! -f "$AGE_IDENTITY" || ! -r "$AGE_IDENTITY" ]]; then
    log_err "age identity file missing, symlinked, or unreadable: $AGE_IDENTITY"
    exit 1
fi
if stat -f '%Lp' "$AGE_IDENTITY" >/dev/null 2>&1; then
    ID_PERM="$(stat -f '%Lp' "$AGE_IDENTITY")"
else
    ID_PERM="$(stat -c '%a' "$AGE_IDENTITY")"
fi
if [[ "$ID_PERM" != "600" && "$ID_PERM" != "400" ]]; then
    log_err "Insecure permissions on age identity file ($ID_PERM); require 600 or 400."
    exit 1
fi

# Validate backup directory outside Git repo
if [[ "$BACKUP_DIR" =~ (^|/)\.\.(/|$) ]]; then
    log_err "Refusing backup directory containing '..' segments: $BACKUP_DIR"
    exit 1
fi
if [[ -L "$BACKUP_DIR" || ! -d "$BACKUP_DIR" ]]; then
    log_err "Backup directory missing or symlinked: $BACKUP_DIR"
    exit 1
fi
REPO_ROOT="$(git -C "$SCRIPT_DIR" rev-parse --show-toplevel 2>/dev/null || (cd "$SCRIPT_DIR/../.." && pwd -P))"
REPO_ROOT_REAL="$(cd "$REPO_ROOT" && pwd -P)"
BACKUP_DIR_REAL="$(cd "$BACKUP_DIR" && pwd -P)"
case "$BACKUP_DIR_REAL" in
    "$REPO_ROOT_REAL"|"$REPO_ROOT_REAL"/*)
        log_err "Refusing to read backups from inside the Git repository ($REPO_ROOT_REAL)."
        exit 1
        ;;
esac

cleanup() {
    local exit_code=$?
    backup_release_shared_lock
    exit "$exit_code"
}
trap cleanup EXIT INT TERM
backup_acquire_shared_lock "$BACKUP_DIR_REAL" "restore-offer-letters"

EXPECTED_VOL_NAME="${PROJECT_NAME}_${VOLUME_KEY}"
if [[ -z "$BACKUP_FILE" ]]; then
    shopt -s nullglob
    candidates=("${BACKUP_DIR_REAL}/${EXPECTED_VOL_NAME}_"*.tar.gz.age)
    shopt -u nullglob
    if [[ ${#candidates[@]} -eq 0 ]]; then
        log_err "No encrypted offer-letter backups found for '${EXPECTED_VOL_NAME}' in $BACKUP_DIR_REAL."
        exit 1
    fi
    BACKUP_FILE="$(printf '%s\n' "${candidates[@]}" | sort | tail -n 1)"
fi

if [[ -L "$BACKUP_FILE" || ! -f "$BACKUP_FILE" || ! -s "$BACKUP_FILE" ]]; then
    log_err "Encrypted backup file missing, symlinked, or empty: $BACKUP_FILE"
    exit 1
fi

BACKUP_PARENT_REAL="$(cd "$(dirname "$BACKUP_FILE")" && pwd -P)"
if [[ "$BACKUP_PARENT_REAL" != "$BACKUP_DIR_REAL" ]]; then
    log_err "Backup file must reside directly inside $BACKUP_DIR_REAL."
    exit 1
fi

AGE_BASENAME="$(basename "$BACKUP_FILE")"
if [[ ! "$AGE_BASENAME" =~ ^${EXPECTED_VOL_NAME}_([0-9]{8}T[0-9]{6}Z)\.tar\.gz\.age$ ]]; then
    log_err "Unexpected offer-letter backup filename format: $AGE_BASENAME"
    exit 1
fi
BACKUP_TS="${BASH_REMATCH[1]}"

SHA_FILE="${BACKUP_FILE}.sha256"
MANIFEST_FILE="${BACKUP_DIR_REAL}/${AGE_BASENAME%.tar.gz.age}.manifest.json"
for companion in "$SHA_FILE" "$MANIFEST_FILE"; do
    if [[ -L "$companion" || ! -f "$companion" || ! -s "$companion" ]]; then
        log_err "Missing, symlinked, or empty companion file: $companion"
        exit 1
    fi
done

if [[ "$SHA256_MODE" == "sha256sum" ]]; then
    (cd "$BACKUP_DIR_REAL" && sha256sum -c "$(basename "$SHA_FILE")" >/dev/null)
else
    (cd "$BACKUP_DIR_REAL" && shasum -a 256 -c "$(basename "$SHA_FILE")" >/dev/null)
fi
SHA_HASH="$(awk '{print $1}' "$SHA_FILE")"

python3 - "$MANIFEST_FILE" "$AGE_BASENAME" "$BACKUP_TS" "$SHA_HASH" "$EXPECTED_BACKUP_TYPE" "$EXPECTED_VOL_NAME" <<'PY'
import json, sys
mpath, bname, ts, shahash, btype, vname = sys.argv[1:7]
with open(mpath, "r", encoding="utf-8") as f:
    data = json.load(f)
assert data.get("encryption_format") == "age", "invalid encryption_format"
assert data.get("backup_type") == btype, "invalid backup_type"
assert data.get("backup_filename") == bname, "backup_filename mismatch"
assert data.get("timestamp_utc") == ts, "timestamp_utc mismatch"
assert data.get("sha256_checksum") == shahash, "sha256_checksum mismatch"
assert data.get("volume_name") == vname, "volume_name mismatch"
PY

# Streaming decryption + gzip integrity + TAR structure & path-traversal/link inspection
age -d -i "$AGE_IDENTITY" "$BACKUP_FILE" | gzip -t

TAR_CHECK="$(age -d -i "$AGE_IDENTITY" "$BACKUP_FILE" | gzip -dc | python3 -c '
import re, sys, tarfile

prefix = sys.argv[1]
file_re = re.compile(r"^" + re.escape(prefix) + r"[0-9]+/[^/]+\.pdf$")
dir_re = re.compile(r"^" + re.escape(prefix) + r"[0-9]+/?$")

try:
    with tarfile.open(fileobj=sys.stdin.buffer, mode="r|") as tf:
        count = 0
        for m in tf:
            count += 1
            raw = m.name
            if raw.startswith("/"):
                sys.exit(2)
            parts = raw.split("/")
            if ".." in parts:
                sys.exit(3)
            if m.issym() or m.islnk() or m.ischr() or m.isblk() or m.isfifo():
                sys.exit(4)
            norm = raw.lstrip("./")
            if not norm or norm == ".":
                continue
            norm = norm.rstrip("/")
            if m.isdir():
                if not dir_re.match(norm):
                    sys.exit(5)
            elif m.isreg():
                if not file_re.match(norm):
                    sys.exit(6)
            else:
                sys.exit(7)
        if count == 0:
            sys.exit(8)
except Exception:
    sys.exit(9)
' "$EXPECTED_PREFIX" && echo "OK" || echo "FAIL")"

if [[ "$TAR_CHECK" != "OK" ]]; then
    log_err "Decrypted TAR archive failed integrity, path-traversal, link, or expected-structure validation."
    exit 1
fi

NOW_UTC="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
if [[ "$APPLY_MODE" -eq 0 ]]; then
    log_info "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_volume=${TARGET_VOL} verify=PASSED restore=VERIFY_ONLY"
    exit 0
fi

# Apply restore into new isolated Docker volume
if ! command -v docker >/dev/null 2>&1; then
    log_err "docker CLI is not available in PATH."
    exit 1
fi

for img in "$HELPER_IMAGE" "$BACKEND_IMAGE"; do
    if ! docker image inspect "$img" >/dev/null 2>&1; then
        log_err "Required local image '$img' is not available (refusing to auto-pull)."
        exit 1
    fi
done

EXISTING_VOLS="$(docker volume ls --filter "name=^${TARGET_VOL}$" --format '{{.Name}}')"
if [[ -n "$EXISTING_VOLS" ]]; then
    log_err "Refusing restore: target volume '$TARGET_VOL' already exists."
    exit 1
fi

if [[ -z "$OWNER_UID_GID" ]]; then
    OWNER_UID_GID="$(docker run --rm --pull=never --network none --entrypoint sh "$BACKEND_IMAGE" -c 'printf "%s:%s" "$(id -u)" "$(id -g)"')"
    if [[ ! "$OWNER_UID_GID" =~ ^[0-9]+:[0-9]+$ ]]; then
        log_err "Failed to determine numeric placetrack UID:GID from '$BACKEND_IMAGE' (got '$OWNER_UID_GID')."
        exit 1
    fi
fi

log_info "Creating isolated target volume '$TARGET_VOL'..."
docker volume create \
    --label "com.docker.compose.project=${PROJECT_NAME}" \
    --label "com.placetrack.restore.source_volume=${EXPECTED_VOL_NAME}" \
    "$TARGET_VOL" >/dev/null

log_info "Streaming decrypted offer-letter archive into '$TARGET_VOL' (owner ${OWNER_UID_GID})..."
if ! age -d -i "$AGE_IDENTITY" "$BACKUP_FILE" \
    | docker run --rm -i --pull=never --network none -v "${TARGET_VOL}:/target:rw" "$HELPER_IMAGE" \
        tar -xzf - -C /target; then
    log_err "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_volume=${TARGET_VOL} stage=extract verify=PASSED restore=FAILED (preserving volume for investigation)"
    exit 1
fi

if ! docker run --rm --pull=never --network none -v "${TARGET_VOL}:/target:rw" "$HELPER_IMAGE" \
    sh -c 'chown -R "$1" /target && find /target -type d -exec chmod 750 {} + && find /target -type f -exec chmod 640 {} +' _ "$OWNER_UID_GID"; then
    log_err "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_volume=${TARGET_VOL} stage=permissions verify=PASSED restore=FAILED (preserving volume for investigation)"
    exit 1
fi

log_info "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_volume=${TARGET_VOL} owner=${OWNER_UID_GID} verify=PASSED restore=SUCCESS"
