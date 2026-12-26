#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.0.0"
EXPECTED_SOURCE_DATABASE="placement_management_docker"
DEFAULT_PROJECT_NAME="placement_management_system_hcl"
DEFAULT_SERVICE_NAME="mysql"
DEFAULT_ENV_FILE="${HOME}/.config/placetrack/docker-test.env"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"

BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
BACKUP_FILE=""
AGE_IDENTITY="${PLACETRACK_AGE_IDENTITY_FILE:-}"
ENV_FILE="${PLACETRACK_DOCKER_ENV_FILE:-$DEFAULT_ENV_FILE}"
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-$DEFAULT_PROJECT_NAME}"
MYSQL_SERVICE="${PLACETRACK_MYSQL_SERVICE:-$DEFAULT_SERVICE_NAME}"
TARGET_DB=""
APPLY_MODE=0
CONFIRM_RESTORE=""

usage() {
    cat <<EOF
PlaceTrack Isolated Docker MySQL Restore & Verification Script (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-file FILE        Encrypted MySQL backup (.sql.gz.age)
                            (if omitted, selects latest valid backup in --backup-dir)
  --backup-dir DIR          Backup directory outside the Git repo
                            (default: ${DEFAULT_BACKUP_DIR})
  --age-identity FILE       Operator age private identity file (mode 600 or 400)
                            (or PLACETRACK_AGE_IDENTITY_FILE)
  --target-db NAME          Isolated scratch target database
                            (default: placetrack_restore_test_<UTC_TIMESTAMP>)
  --apply                   Execute restore into --target-db (default: verify-only)
  --confirm-restore NAME    Required with --apply; must match --target-db exactly
  --env-file FILE           Docker Compose env file (default: ${DEFAULT_ENV_FILE})
  --project-name NAME       Docker Compose project name (default: ${DEFAULT_PROJECT_NAME})
  --service NAME            MySQL Compose service name (default: ${DEFAULT_SERVICE_NAME})
  -h, --help                Show this help message

Safety:
  Verify-only by default. Never touches host MySQL ('placement_management') or overwrites
  'placement_management_docker' or any existing database.
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --backup-file)
            [[ $# -ge 2 ]] || { log_err "--backup-file requires a value"; exit 2; }
            BACKUP_FILE="$2"
            shift 2
            ;;
        --backup-dir)
            [[ $# -ge 2 ]] || { log_err "--backup-dir requires a value"; exit 2; }
            BACKUP_DIR="$2"
            shift 2
            ;;
        --age-identity)
            [[ $# -ge 2 ]] || { log_err "--age-identity requires a value"; exit 2; }
            AGE_IDENTITY="$2"
            shift 2
            ;;
        --target-db)
            [[ $# -ge 2 ]] || { log_err "--target-db requires a value"; exit 2; }
            TARGET_DB="$2"
            shift 2
            ;;
        --apply)
            APPLY_MODE=1
            shift
            ;;
        --confirm-restore)
            [[ $# -ge 2 ]] || { log_err "--confirm-restore requires a value"; exit 2; }
            CONFIRM_RESTORE="$2"
            shift 2
            ;;
        --env-file)
            [[ $# -ge 2 ]] || { log_err "--env-file requires a value"; exit 2; }
            ENV_FILE="$2"
            shift 2
            ;;
        --project-name)
            [[ $# -ge 2 ]] || { log_err "--project-name requires a value"; exit 2; }
            PROJECT_NAME="$2"
            shift 2
            ;;
        --service)
            [[ $# -ge 2 ]] || { log_err "--service requires a value"; exit 2; }
            MYSQL_SERVICE="$2"
            shift 2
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

umask 077

if [[ ! "$PROJECT_NAME" =~ ^[a-zA-Z0-9._-]+$ ]]; then
    log_err "Invalid project name '$PROJECT_NAME'."
    exit 2
fi

if [[ ! "$MYSQL_SERVICE" =~ ^[a-zA-Z0-9._-]+$ ]]; then
    log_err "Invalid service name '$MYSQL_SERVICE'."
    exit 2
fi

if [[ -z "$TARGET_DB" ]]; then
    TARGET_DB="placetrack_restore_test_$(date -u +%Y%m%dT%H%M%SZ)"
fi

if [[ ! "$TARGET_DB" =~ ^[a-zA-Z_][a-zA-Z0-9_]{0,63}$ ]]; then
    log_err "Invalid target database identifier '$TARGET_DB'."
    exit 2
fi

case "$TARGET_DB" in
    placement_management|placement_management_docker|mysql|information_schema|performance_schema|sys)
        log_err "Refusing protected target database '$TARGET_DB'."
        exit 1
        ;;
esac

if [[ "$APPLY_MODE" -eq 1 && "$CONFIRM_RESTORE" != "$TARGET_DB" ]]; then
    log_err "--apply requires --confirm-restore '$TARGET_DB' (got '${CONFIRM_RESTORE:-<empty>}')."
    exit 2
fi

# 1. Verify required tools
for tool in age gzip python3; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        log_err "$tool CLI is not available in PATH."
        exit 1
    fi
done
backup_init_sha256_mode

# 2. Validate age identity file without printing or leaking contents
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

# 3. Validate backup directory outside Git repo (never create backup dir on restore)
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

# 4. Acquire shared atomic lock
cleanup() {
    local exit_code=$?
    backup_release_shared_lock
    exit "$exit_code"
}
trap cleanup EXIT INT TERM
backup_acquire_shared_lock "$BACKUP_DIR_REAL" "restore-mysql"

# 5. Resolve and validate backup set (.age + .sha256 + .manifest.json)
if [[ -z "$BACKUP_FILE" ]]; then
    shopt -s nullglob
    candidates=("${BACKUP_DIR_REAL}"/placement_management_docker_*.sql.gz.age)
    shopt -u nullglob
    if [[ ${#candidates[@]} -eq 0 ]]; then
        log_err "No encrypted MySQL backups found in $BACKUP_DIR_REAL."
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
if [[ ! "$AGE_BASENAME" =~ ^placement_management_docker_([0-9]{8}T[0-9]{6}Z)\.sql\.gz\.age$ ]]; then
    log_err "Unexpected MySQL backup filename format: $AGE_BASENAME"
    exit 1
fi
BACKUP_TS="${BASH_REMATCH[1]}"

SHA_FILE="${BACKUP_FILE}.sha256"
MANIFEST_FILE="${BACKUP_DIR_REAL}/${AGE_BASENAME%.sql.gz.age}.manifest.json"

for companion in "$SHA_FILE" "$MANIFEST_FILE"; do
    if [[ -L "$companion" || ! -f "$companion" || ! -s "$companion" ]]; then
        log_err "Missing, symlinked, or empty companion file: $companion"
        exit 1
    fi
done

# Verify SHA-256 checksum
if [[ "$SHA256_MODE" == "sha256sum" ]]; then
    (cd "$BACKUP_DIR_REAL" && sha256sum -c "$(basename "$SHA_FILE")" >/dev/null)
else
    (cd "$BACKUP_DIR_REAL" && shasum -a 256 -c "$(basename "$SHA_FILE")" >/dev/null)
fi
SHA_HASH="$(awk '{print $1}' "$SHA_FILE")"

# Verify manifest consistency
python3 - "$MANIFEST_FILE" "$AGE_BASENAME" "$BACKUP_TS" "$SHA_HASH" <<'PY'
import json, sys
mpath, bname, ts, shahash = sys.argv[1:5]
with open(mpath, "r", encoding="utf-8") as f:
    data = json.load(f)
assert data.get("encryption_format") == "age", "invalid encryption_format"
assert data.get("backup_type") == "mysql", "invalid backup_type"
assert data.get("backup_filename") == bname, "backup_filename mismatch"
assert data.get("timestamp_utc") == ts, "timestamp_utc mismatch"
assert data.get("sha256_checksum") == shahash, "sha256_checksum mismatch"
PY

# 6. Streaming decryption + gzip integrity + SQL structure verification (no plaintext files on disk)
age -d -i "$AGE_IDENTITY" "$BACKUP_FILE" | gzip -t

SQL_CHECK="$(age -d -i "$AGE_IDENTITY" "$BACKUP_FILE" | gzip -dc | python3 -c '
import sys
found_marker = False
non_empty = False
for line in sys.stdin:
    if not non_empty and line.strip():
        non_empty = True
    if not found_marker:
        u = line.upper()
        if "CREATE TABLE" in u or "INSERT INTO" in u or "MYSQL DUMP" in u:
            found_marker = True
sys.exit(0 if (non_empty and found_marker) else 1)
' && echo "OK" || echo "FAIL")"

if [[ "$SQL_CHECK" != "OK" ]]; then
    log_err "Decrypted SQL stream is empty or missing expected MySQL schema/data markers."
    exit 1
fi

NOW_UTC="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
if [[ "$APPLY_MODE" -eq 0 ]]; then
    log_info "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_db=${TARGET_DB} verify=PASSED restore=VERIFY_ONLY"
    exit 0
fi

# 7. Execute scratch-database restore inside Docker MySQL container (--apply mode)
if ! command -v docker >/dev/null 2>&1; then
    log_err "docker CLI is not available in PATH."
    exit 1
fi
if [[ ! -r "$ENV_FILE" ]]; then
    log_err "Compose env file not found or unreadable: $ENV_FILE"
    exit 1
fi
COMPOSE_FILE="${REPO_ROOT_REAL}/docker-compose.yml"
if [[ ! -f "$COMPOSE_FILE" ]]; then
    log_err "Compose file not found: $COMPOSE_FILE"
    exit 1
fi

CONTAINER_ID="$(docker compose -f "$COMPOSE_FILE" --project-name "$PROJECT_NAME" --env-file "$ENV_FILE" ps -q "$MYSQL_SERVICE" | head -n 1)"
if [[ -z "$CONTAINER_ID" ]]; then
    log_err "MySQL service '$MYSQL_SERVICE' container not found for project '$PROJECT_NAME'."
    exit 1
fi

CONTAINER_STATE="$(docker inspect "$CONTAINER_ID" --format '{{.State.Running}} {{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}')"
RUNNING_FLAG="${CONTAINER_STATE%% *}"
HEALTH_STATUS="${CONTAINER_STATE#* }"
if [[ "$RUNNING_FLAG" != "true" || "$HEALTH_STATUS" != "healthy" ]]; then
    log_err "MySQL container '$CONTAINER_ID' must be running and healthy (state: $CONTAINER_STATE)."
    exit 1
fi

CONTAINER_DB="$(docker exec "$CONTAINER_ID" printenv MYSQL_DATABASE || true)"
if [[ "$CONTAINER_DB" != "$EXPECTED_SOURCE_DATABASE" ]]; then
    log_err "Refusing restore: container MYSQL_DATABASE is '${CONTAINER_DB:-<unset>}', expected '$EXPECTED_SOURCE_DATABASE'."
    exit 1
fi

EXISTS_CHECK="$(docker exec "$CONTAINER_ID" sh -c \
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -s -e "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = '\''$1'\'';"' _ "$TARGET_DB")"

if [[ "$EXISTS_CHECK" != "0" ]]; then
    log_err "Refusing restore: target database '$TARGET_DB' already exists (or could not be verified empty)."
    exit 1
fi

log_info "Creating isolated scratch database '$TARGET_DB'..."
docker exec "$CONTAINER_ID" sh -c \
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -e "CREATE DATABASE \`$1\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"' _ "$TARGET_DB"

log_info "Streaming decrypted SQL into '$TARGET_DB'..."
if age -d -i "$AGE_IDENTITY" "$BACKUP_FILE" \
    | gzip -dc \
    | docker exec -i "$CONTAINER_ID" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot "$1"' _ "$TARGET_DB"; then
    log_info "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_db=${TARGET_DB} verify=PASSED restore=SUCCESS"
else
    log_err "AUDIT: ts=${NOW_UTC} backup=${AGE_BASENAME} sha256=${SHA_HASH} target_db=${TARGET_DB} verify=PASSED restore=FAILED (preserving '$TARGET_DB' for investigation)"
    exit 1
fi
