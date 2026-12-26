#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.1.0"
DEFAULT_PROJECT_NAME="placement_management_system_hcl"
DEFAULT_VOLUME_KEY="offer_letter_storage"
DEFAULT_CONTAINER_MOUNT_PATH="/app/storage/offer-letters"
DEFAULT_HELPER_IMAGE="alpine"
DEFAULT_ENV_FILE="${HOME}/.config/placetrack/docker-test.env"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"

BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
ENV_FILE="${PLACETRACK_DOCKER_ENV_FILE:-}"
ENV_FILE_EXPLICIT=0
if [[ -n "$ENV_FILE" ]]; then
    ENV_FILE_EXPLICIT=1
fi
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-$DEFAULT_PROJECT_NAME}"
PROJECT_NAME_EXPLICIT=0
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
    PROJECT_NAME_EXPLICIT=1
fi
VOLUME_KEY="${PLACETRACK_OFFER_LETTER_VOLUME_KEY:-$DEFAULT_VOLUME_KEY}"
HELPER_IMAGE="${PLACETRACK_HELPER_IMAGE:-$DEFAULT_HELPER_IMAGE}"
TIMESTAMP_OVERRIDE="${PLACETRACK_BACKUP_TIMESTAMP:-}"
ENV_AGE_RECIPIENT="${PLACETRACK_AGE_RECIPIENT:-}"
ENV_AGE_RECIPIENT_FILE="${PLACETRACK_AGE_RECIPIENT_FILE:-}"
CLI_AGE_RECIPIENT=""
CLI_AGE_RECIPIENT_SET=0
CLI_AGE_RECIPIENT_FILE=""
CLI_AGE_RECIPIENT_FILE_SET=0

usage() {
    cat <<EOF
PlaceTrack Isolated Docker Offer-Letter Storage Backup Script (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-dir DIR          Backup output directory outside the Git repo
                            (default: ${DEFAULT_BACKUP_DIR}, or PLACETRACK_BACKUP_DIR)
  --env-file FILE           Optional Docker Compose env file path for COMPOSE_PROJECT_NAME
                            (default: ${DEFAULT_ENV_FILE}, or PLACETRACK_DOCKER_ENV_FILE)
  --project-name NAME       Docker Compose project name
                            (default: ${DEFAULT_PROJECT_NAME}, or COMPOSE_PROJECT_NAME)
  --volume-key KEY          Compose volume key
                            (default: ${DEFAULT_VOLUME_KEY}, or PLACETRACK_OFFER_LETTER_VOLUME_KEY)
  --helper-image IMG        Locally available temporary helper container image
                            (default: ${DEFAULT_HELPER_IMAGE}, or PLACETRACK_HELPER_IMAGE)
  --age-recipient KEY       age public recipient key (age1...)
                            (or PLACETRACK_AGE_RECIPIENT)
  --age-recipient-file FILE File containing age public recipient key
                            (or PLACETRACK_AGE_RECIPIENT_FILE)
  -h, --help                Show this help message

Safety:
  Mounts ONLY the offer-letter storage Docker volume read-only (:ro) with --pull=never --network none.
  Streams compressed archive directly into age encryption (.tar.gz.age).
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
            ENV_FILE_EXPLICIT=1
            shift 2
            ;;
        --project-name)
            [[ $# -ge 2 ]] || { log_err "--project-name requires a value"; exit 2; }
            PROJECT_NAME="$2"
            PROJECT_NAME_EXPLICIT=1
            shift 2
            ;;
        --volume-key)
            [[ $# -ge 2 ]] || { log_err "--volume-key requires a value"; exit 2; }
            VOLUME_KEY="$2"
            shift 2
            ;;
        --helper-image)
            [[ $# -ge 2 ]] || { log_err "--helper-image requires a value"; exit 2; }
            HELPER_IMAGE="$2"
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

if [[ "$ENV_FILE_EXPLICIT" -eq 1 ]]; then
    if [[ ! -r "$ENV_FILE" ]]; then
        log_err "Compose env file not found or unreadable: $ENV_FILE"
        exit 1
    fi
elif [[ -z "$ENV_FILE" && -r "$DEFAULT_ENV_FILE" ]]; then
    ENV_FILE="$DEFAULT_ENV_FILE"
fi

if [[ -n "$ENV_FILE" && -r "$ENV_FILE" && "$PROJECT_NAME_EXPLICIT" -eq 0 ]]; then
    PARSED_PROJECT="$(backup_parse_env_key "$ENV_FILE" "COMPOSE_PROJECT_NAME")"
    if [[ -n "$PARSED_PROJECT" ]]; then
        PROJECT_NAME="$PARSED_PROJECT"
    fi
fi

if [[ ! "$PROJECT_NAME" =~ ^[a-zA-Z0-9._-]+$ ]]; then
    log_err "Invalid project name '$PROJECT_NAME': must match ^[a-zA-Z0-9._-]+$"
    exit 2
fi

if [[ ! "$VOLUME_KEY" =~ ^[a-zA-Z0-9._-]+$ ]]; then
    log_err "Invalid volume key '$VOLUME_KEY': must match ^[a-zA-Z0-9._-]+$"
    exit 2
fi

if [[ ! "$HELPER_IMAGE" =~ ^[a-zA-Z0-9._:/-]+$ ]]; then
    log_err "Invalid helper image '$HELPER_IMAGE'."
    exit 2
fi

backup_resolve_timestamp "$TIMESTAMP_OVERRIDE"

# 1. Verify required tools and encryption recipient
for tool in docker gzip tar; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        log_err "$tool CLI is not available in PATH."
        exit 1
    fi
done

backup_init_sha256_mode
backup_require_age_and_recipient \
    "$CLI_AGE_RECIPIENT_SET" "$CLI_AGE_RECIPIENT" \
    "$CLI_AGE_RECIPIENT_FILE_SET" "$CLI_AGE_RECIPIENT_FILE" \
    "$ENV_AGE_RECIPIENT" "$ENV_AGE_RECIPIENT_FILE"

# 2. Ensure backup destination is outside the Git repository BEFORE creating any directory
REPO_ROOT="$(git -C "$SCRIPT_DIR" rev-parse --show-toplevel 2>/dev/null || (cd "$SCRIPT_DIR/../.." && pwd -P))"
REPO_ROOT_REAL="$(cd "$REPO_ROOT" && pwd -P)"
backup_prepare_dir_outside_repo "$BACKUP_DIR" "$REPO_ROOT_REAL"

# 3. Acquire shared atomic lock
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

backup_acquire_shared_lock "$BACKUP_DIR_REAL" "backup-offer-letters"

# 4. Verify target Docker volume exists and matches Compose project identity
VOLUME_NAME="${PROJECT_NAME}_${VOLUME_KEY}"

MATCHING_VOLUMES="$(docker volume ls --filter "name=^${VOLUME_NAME}$" --format '{{.Name}}')"
MATCH_COUNT="$(printf '%s\n' "$MATCHING_VOLUMES" | sed '/^$/d' | wc -l | tr -d ' ')"

if [[ "$MATCH_COUNT" -eq 0 ]]; then
    log_err "Expected Docker volume '$VOLUME_NAME' does not exist."
    exit 1
fi

if [[ "$MATCH_COUNT" -ne 1 ]]; then
    log_err "Ambiguous Docker volume lookup for '$VOLUME_NAME' (found $MATCH_COUNT matches)."
    exit 1
fi

if [[ "$MATCHING_VOLUMES" != "$VOLUME_NAME" ]]; then
    log_err "Resolved Docker volume '$MATCHING_VOLUMES' does not match expected '$VOLUME_NAME'."
    exit 1
fi

VOL_META="$(docker volume inspect "$VOLUME_NAME" --format '{{.Name}}|{{index .Labels "com.docker.compose.project"}}|{{index .Labels "com.docker.compose.volume"}}')"
IFS='|' read -r INSPECT_NAME INSPECT_PROJECT INSPECT_VOL_KEY <<< "$VOL_META"

if [[ "$INSPECT_NAME" != "$VOLUME_NAME" ]]; then
    log_err "Volume inspect name mismatch: '$INSPECT_NAME' vs '$VOLUME_NAME'."
    exit 1
fi

if [[ -z "$INSPECT_PROJECT" || "$INSPECT_PROJECT" != "$PROJECT_NAME" ]]; then
    log_err "Volume Compose project label missing or mismatched: '${INSPECT_PROJECT:-<empty>}' vs '$PROJECT_NAME'."
    exit 1
fi

if [[ -z "$INSPECT_VOL_KEY" || "$INSPECT_VOL_KEY" != "$VOLUME_KEY" ]]; then
    log_err "Volume Compose key label missing or mismatched: '${INSPECT_VOL_KEY:-<empty>}' vs '$VOLUME_KEY'."
    exit 1
fi

if ! docker image inspect "$HELPER_IMAGE" >/dev/null 2>&1; then
    log_err "Helper image '$HELPER_IMAGE' is not available locally (refusing to auto-pull)."
    exit 1
fi

# 5. Prepare unique encrypted output paths
TIMESTAMP_UTC="$RESOLVED_TIMESTAMP_UTC"
BASE_NAME="${VOLUME_NAME}_${TIMESTAMP_UTC}"
FINAL_AGE="${BACKUP_DIR_REAL}/${BASE_NAME}.tar.gz.age"
FINAL_SHA="${FINAL_AGE}.sha256"
FINAL_MANIFEST="${BACKUP_DIR_REAL}/${BASE_NAME}.manifest.json"
TMP_AGE="${BACKUP_DIR_REAL}/.${BASE_NAME}.$$.tmp.tar.gz.age"

if [[ -e "$FINAL_AGE" || -e "$FINAL_SHA" || -e "$FINAL_MANIFEST" ]]; then
    log_err "Target backup artifact already exists for timestamp $TIMESTAMP_UTC; refusing to overwrite."
    exit 1
fi

# 6. Stream tar.gz directly into age encryption (no plaintext archive written to disk)
log_info "Starting encrypted read-only archive of volume '${VOLUME_NAME}'..."
docker run --rm --pull=never --network none -v "${VOLUME_NAME}:/source:ro" "$HELPER_IMAGE" \
    tar -czf - -C /source . \
    | age -r "$RESOLVED_AGE_RECIPIENT" -o "$TMP_AGE"

if [[ ! -s "$TMP_AGE" ]]; then
    log_err "Generated encrypted offer-letter archive is empty."
    exit 1
fi

mv "$TMP_AGE" "$FINAL_AGE"
TMP_AGE=""
CREATED_AGE="$FINAL_AGE"
chmod 600 "$FINAL_AGE"

# 7. Generate and verify SHA-256 checksum on encrypted artifact
CREATED_SHA="$FINAL_SHA"
backup_write_and_verify_sha256 "$BACKUP_DIR_REAL" "$FINAL_AGE" "$FINAL_SHA"
AGE_BASENAME="$(basename "$FINAL_AGE")"
FILE_SIZE_BYTES="$(wc -c < "$FINAL_AGE" | tr -d ' ')"

# 8. Write non-secret metadata manifest
cat > "$FINAL_MANIFEST" <<EOF
{
  "script_version": "${SCRIPT_VERSION}",
  "backup_type": "offer_letter_volume",
  "timestamp_utc": "${TIMESTAMP_UTC}",
  "compose_project": "${PROJECT_NAME}",
  "volume_key": "${VOLUME_KEY}",
  "volume_name": "${VOLUME_NAME}",
  "container_mount_path": "${DEFAULT_CONTAINER_MOUNT_PATH}",
  "source_mount_mode": "ro",
  "backup_filename": "${AGE_BASENAME}",
  "file_size_bytes": ${FILE_SIZE_BYTES},
  "checksum_algorithm": "SHA-256",
  "sha256_checksum": "${RESOLVED_CHECKSUM}",
  "encryption_format": "age",
  "age_recipient": "${RESOLVED_AGE_RECIPIENT}",
  "consistency_note": "Filesystem snapshot; not transactionally synchronized with MySQL database writes."
}
EOF
chmod 600 "$FINAL_MANIFEST"
CREATED_AGE=""
CREATED_SHA=""

log_info "Encrypted offer-letter volume backup completed: ${FINAL_AGE} (${FILE_SIZE_BYTES} bytes, sha256=${RESOLVED_CHECKSUM})"
