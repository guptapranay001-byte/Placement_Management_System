#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.1.0"
EXPECTED_DATABASE="placement_management_docker"
DEFAULT_PROJECT_NAME="placement_management_system_hcl"
DEFAULT_SERVICE_NAME="mysql"
DEFAULT_ENV_FILE="${HOME}/.config/placetrack/docker-test.env"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"
MYSQLDUMP_OPTS="--single-transaction --quick --no-tablespaces --routines --triggers --hex-blob --set-gtid-purged=OFF"

BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
ENV_FILE="${PLACETRACK_DOCKER_ENV_FILE:-$DEFAULT_ENV_FILE}"
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-$DEFAULT_PROJECT_NAME}"
MYSQL_SERVICE="${PLACETRACK_MYSQL_SERVICE:-$DEFAULT_SERVICE_NAME}"
GZIP_LEVEL="${PLACETRACK_BACKUP_GZIP_LEVEL:-9}"
TIMESTAMP_OVERRIDE="${PLACETRACK_BACKUP_TIMESTAMP:-}"
ENV_AGE_RECIPIENT="${PLACETRACK_AGE_RECIPIENT:-}"
ENV_AGE_RECIPIENT_FILE="${PLACETRACK_AGE_RECIPIENT_FILE:-}"
CLI_AGE_RECIPIENT=""
CLI_AGE_RECIPIENT_SET=0
CLI_AGE_RECIPIENT_FILE=""
CLI_AGE_RECIPIENT_FILE_SET=0

usage() {
    cat <<EOF
PlaceTrack Isolated Docker MySQL Backup Script (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-dir DIR          Backup output directory outside the Git repo
                            (default: ${DEFAULT_BACKUP_DIR}, or PLACETRACK_BACKUP_DIR)
  --env-file FILE           Docker Compose env file
                            (default: ${DEFAULT_ENV_FILE}, or PLACETRACK_DOCKER_ENV_FILE)
  --project-name NAME       Docker Compose project name
                            (default: ${DEFAULT_PROJECT_NAME}, or COMPOSE_PROJECT_NAME)
  --service NAME            MySQL Compose service name
                            (default: ${DEFAULT_SERVICE_NAME}, or PLACETRACK_MYSQL_SERVICE)
  --age-recipient KEY       age public recipient key (age1...)
                            (or PLACETRACK_AGE_RECIPIENT)
  --age-recipient-file FILE File containing age public recipient key
                            (or PLACETRACK_AGE_RECIPIENT_FILE)
  -h, --help                Show this help message

Safety:
  Targets ONLY '${EXPECTED_DATABASE}' inside the isolated Docker Compose stack.
  Streams compressed output directly into age encryption (.sql.gz.age).
  Never accesses host MySQL ('placement_management') or prints credentials.
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --backup-dir)
            [[ $# -ge 2 ]] || { log_err "--backup-dir requires a value"; exit 2; }
            BACKUP_DIR="$2"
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
        --age-recipient)
            [[ $# -ge 2 ]] || { log_err "--age-recipient requires a value"; exit 2; }
            CLI_AGE_RECIPIENT="$2"
            CLI_AGE_RECIPIENT_SET=1
            shift 2
            ;;
        --age-recipient-file)
            [[ $# -ge 2 ]] || { log_err "--age-recipient-file requires a value"; exit 2; }
            CLI_AGE_RECIPIENT_FILE="$2"
            CLI_AGE_RECIPIENT_FILE_SET=1
            shift 2
            ;;
        --timestamp)
            [[ $# -ge 2 ]] || { log_err "--timestamp requires a value"; exit 2; }
            TIMESTAMP_OVERRIDE="$2"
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
    log_err "Invalid project name '$PROJECT_NAME': must match ^[a-zA-Z0-9._-]+$"
    exit 2
fi

if [[ ! "$MYSQL_SERVICE" =~ ^[a-zA-Z0-9._-]+$ ]]; then
    log_err "Invalid service name '$MYSQL_SERVICE': must match ^[a-zA-Z0-9._-]+$"
    exit 2
fi

backup_resolve_timestamp "$TIMESTAMP_OVERRIDE"

# 1. Verify required tools and encryption recipient
if ! command -v docker >/dev/null 2>&1; then
    log_err "docker CLI is not available in PATH."
    exit 1
fi

if ! command -v gzip >/dev/null 2>&1; then
    log_err "gzip is not available in PATH."
    exit 1
fi

backup_init_sha256_mode
backup_require_age_and_recipient \
    "$CLI_AGE_RECIPIENT_SET" "$CLI_AGE_RECIPIENT" \
    "$CLI_AGE_RECIPIENT_FILE_SET" "$CLI_AGE_RECIPIENT_FILE" \
    "$ENV_AGE_RECIPIENT" "$ENV_AGE_RECIPIENT_FILE"

# 2. Verify env file exists and MYSQL_DATABASE is strictly placement_management_docker
if [[ ! -r "$ENV_FILE" ]]; then
    log_err "Compose env file not found or unreadable: $ENV_FILE"
    exit 1
fi

ENV_DB="$(backup_parse_env_key "$ENV_FILE" "MYSQL_DATABASE")"
if [[ -n "$ENV_DB" && "$ENV_DB" != "$EXPECTED_DATABASE" ]]; then
    log_err "Refusing to run: MYSQL_DATABASE in env file is '$ENV_DB', expected '$EXPECTED_DATABASE'."
    exit 1
fi

# 3. Ensure backup destination is outside the Git repository BEFORE creating any directory
REPO_ROOT="$(git -C "$SCRIPT_DIR" rev-parse --show-toplevel 2>/dev/null || (cd "$SCRIPT_DIR/../.." && pwd -P))"
REPO_ROOT_REAL="$(cd "$REPO_ROOT" && pwd -P)"
backup_prepare_dir_outside_repo "$BACKUP_DIR" "$REPO_ROOT_REAL"

# 4. Acquire shared atomic lock to prevent overlapping backup or cleanup executions
TMP_AGE=""
CREATED_AGE=""
CREATED_SHA=""

cleanup() {
    local exit_code=$?
    if [[ -n "$TMP_AGE" && -e "$TMP_AGE" ]]; then
        rm -f "$TMP_AGE"
    fi
    if [[ "$exit_code" -ne 0 ]]; then
        [[ -n "$CREATED_AGE" && -e "$CREATED_AGE" ]] && rm -f "$CREATED_AGE"
        [[ -n "$CREATED_SHA" && -e "$CREATED_SHA" ]] && rm -f "$CREATED_SHA"
    fi
    backup_release_shared_lock
    exit "$exit_code"
}
trap cleanup EXIT INT TERM

backup_acquire_shared_lock "$BACKUP_DIR_REAL" "backup-mysql"

# 5. Verify Compose project and MySQL container state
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

if [[ "$RUNNING_FLAG" != "true" ]]; then
    log_err "MySQL container '$CONTAINER_ID' is not running."
    exit 1
fi

if [[ "$HEALTH_STATUS" != "healthy" ]]; then
    log_err "MySQL container '$CONTAINER_ID' is not healthy (status: $HEALTH_STATUS)."
    exit 1
fi

CONTAINER_DB="$(docker exec "$CONTAINER_ID" printenv MYSQL_DATABASE || true)"
if [[ "$CONTAINER_DB" != "$EXPECTED_DATABASE" ]]; then
    log_err "Refusing to run: container MYSQL_DATABASE is '${CONTAINER_DB:-<unset>}', expected '$EXPECTED_DATABASE'."
    exit 1
fi

# 6. Prepare unique encrypted output paths (never overwrite existing backups)
TIMESTAMP_UTC="$RESOLVED_TIMESTAMP_UTC"
BASE_NAME="${EXPECTED_DATABASE}_${TIMESTAMP_UTC}"
FINAL_AGE="${BACKUP_DIR_REAL}/${BASE_NAME}.sql.gz.age"
FINAL_SHA="${FINAL_AGE}.sha256"
FINAL_MANIFEST="${BACKUP_DIR_REAL}/${BASE_NAME}.manifest.json"
TMP_AGE="${BACKUP_DIR_REAL}/.${BASE_NAME}.$$.tmp.sql.gz.age"

if [[ -e "$FINAL_AGE" || -e "$FINAL_SHA" || -e "$FINAL_MANIFEST" ]]; then
    log_err "Target backup artifact already exists for timestamp $TIMESTAMP_UTC; refusing to overwrite."
    exit 1
fi

# 7. Stream mysqldump -> gzip -> age directly (no plaintext archive written to disk)
log_info "Starting encrypted logical backup of '${EXPECTED_DATABASE}' from container '${CONTAINER_ID}'..."
docker exec "$CONTAINER_ID" sh -c \
    "MYSQL_PWD=\"\$MYSQL_PASSWORD\" exec mysqldump ${MYSQLDUMP_OPTS} -u\"\$MYSQL_USER\" \"\$MYSQL_DATABASE\"" \
    | gzip "-${GZIP_LEVEL}" \
    | age -r "$RESOLVED_AGE_RECIPIENT" -o "$TMP_AGE"

if [[ ! -s "$TMP_AGE" ]]; then
    log_err "Generated encrypted backup artifact is empty."
    exit 1
fi

mv "$TMP_AGE" "$FINAL_AGE"
TMP_AGE=""
CREATED_AGE="$FINAL_AGE"
chmod 600 "$FINAL_AGE"

# 8. Generate and verify SHA-256 checksum on encrypted artifact
CREATED_SHA="$FINAL_SHA"
backup_write_and_verify_sha256 "$BACKUP_DIR_REAL" "$FINAL_AGE" "$FINAL_SHA"
AGE_BASENAME="$(basename "$FINAL_AGE")"
FILE_SIZE_BYTES="$(wc -c < "$FINAL_AGE" | tr -d ' ')"

# 9. Write non-secret metadata manifest
cat > "$FINAL_MANIFEST" <<EOF
{
  "script_version": "${SCRIPT_VERSION}",
  "backup_type": "mysql",
  "timestamp_utc": "${TIMESTAMP_UTC}",
  "database_name": "${EXPECTED_DATABASE}",
  "compose_project": "${PROJECT_NAME}",
  "mysql_service": "${MYSQL_SERVICE}",
  "backup_filename": "${AGE_BASENAME}",
  "file_size_bytes": ${FILE_SIZE_BYTES},
  "checksum_algorithm": "SHA-256",
  "sha256_checksum": "${RESOLVED_CHECKSUM}",
  "encryption_format": "age",
  "age_recipient": "${RESOLVED_AGE_RECIPIENT}",
  "mysqldump_options": "${MYSQLDUMP_OPTS}"
}
EOF
chmod 600 "$FINAL_MANIFEST"
CREATED_AGE=""
CREATED_SHA=""

log_info "Encrypted MySQL backup completed: ${FINAL_AGE} (${FILE_SIZE_BYTES} bytes, sha256=${RESOLVED_CHECKSUM})"
