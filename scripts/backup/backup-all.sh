#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.0.0"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"
DEFAULT_ENV_FILE="${HOME}/.config/placetrack/docker-test.env"
DEFAULT_PROJECT_NAME="placement_management_system_hcl"
DEFAULT_HELPER_IMAGE="alpine"

BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
ENV_FILE="${PLACETRACK_DOCKER_ENV_FILE:-$DEFAULT_ENV_FILE}"
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-$DEFAULT_PROJECT_NAME}"
PROJECT_NAME_EXPLICIT=0
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
    PROJECT_NAME_EXPLICIT=1
fi
HELPER_IMAGE="${PLACETRACK_HELPER_IMAGE:-$DEFAULT_HELPER_IMAGE}"
SCRIPTS_DIR="${PLACETRACK_BACKUP_SCRIPTS_DIR:-$SCRIPT_DIR}"
TIMESTAMP_OVERRIDE="${PLACETRACK_BACKUP_TIMESTAMP:-}"

CLI_AGE_RECIPIENT=""
CLI_AGE_RECIPIENT_SET=0
CLI_AGE_RECIPIENT_FILE=""
CLI_AGE_RECIPIENT_FILE_SET=0
ENV_AGE_RECIPIENT="${PLACETRACK_AGE_RECIPIENT:-}"
ENV_AGE_RECIPIENT_FILE="${PLACETRACK_AGE_RECIPIENT_FILE:-}"

usage() {
    cat <<EOF
PlaceTrack Full Encrypted Backup Orchestrator (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-dir DIR          Backup output directory outside the Git repo
  --env-file FILE           Docker Compose env file
  --project-name NAME       Docker Compose project name
  --helper-image IMG        Locally available helper image for volume backups
  --age-recipient KEY       age public recipient key (age1...)
  --age-recipient-file FILE File containing age public recipient key
  --scripts-dir DIR         Directory containing individual backup scripts (default: script dir)
  -h, --help                Show this help message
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
            PROJECT_NAME_EXPLICIT=1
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
        --scripts-dir)
            [[ $# -ge 2 ]] || { log_err "--scripts-dir requires a value"; exit 2; }
            SCRIPTS_DIR="$2"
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
    log_err "Invalid project name '$PROJECT_NAME'."
    exit 2
fi

if [[ ! "$HELPER_IMAGE" =~ ^[a-zA-Z0-9._:/-]+$ ]]; then
    log_err "Invalid helper image '$HELPER_IMAGE'."
    exit 2
fi

backup_resolve_timestamp "$TIMESTAMP_OVERRIDE"
BACKUP_SET_TIMESTAMP="$RESOLVED_TIMESTAMP_UTC"

# Validate destination outside Git repository before creating directory/lock
REPO_ROOT="$(git -C "$SCRIPT_DIR" rev-parse --show-toplevel 2>/dev/null || (cd "$SCRIPT_DIR/../.." && pwd -P))"
REPO_ROOT_REAL="$(cd "$REPO_ROOT" && pwd -P)"
backup_prepare_dir_outside_repo "$BACKUP_DIR" "$REPO_ROOT_REAL"

# Acquire shared atomic lock and export parent token to child scripts
cleanup() {
    local exit_code=$?
    backup_release_shared_lock
    exit "$exit_code"
}
trap cleanup EXIT INT TERM

backup_acquire_shared_lock "$BACKUP_DIR_REAL" "backup-all"
export PLACETRACK_PARENT_LOCK_DIR="$SHARED_LOCK_DIR"
export PLACETRACK_PARENT_LOCK_TOKEN="$SHARED_LOCK_TOKEN"

# Build common recipient args (preserving exact CLI/env precedence)
RECIPIENT_ARGS=()
if [[ "$CLI_AGE_RECIPIENT_SET" -eq 1 && "$CLI_AGE_RECIPIENT_FILE_SET" -eq 1 ]]; then
    log_err "Ambiguous age configuration: specify either --age-recipient or --age-recipient-file, not both."
    exit 1
elif [[ "$CLI_AGE_RECIPIENT_SET" -eq 1 ]]; then
    RECIPIENT_ARGS=(--age-recipient "$CLI_AGE_RECIPIENT")
elif [[ "$CLI_AGE_RECIPIENT_FILE_SET" -eq 1 ]]; then
    RECIPIENT_ARGS=(--age-recipient-file "$CLI_AGE_RECIPIENT_FILE")
elif [[ -n "$ENV_AGE_RECIPIENT" && -n "$ENV_AGE_RECIPIENT_FILE" ]]; then
    log_err "Ambiguous age configuration: specify either PLACETRACK_AGE_RECIPIENT or PLACETRACK_AGE_RECIPIENT_FILE, not both."
    exit 1
elif [[ -n "$ENV_AGE_RECIPIENT" ]]; then
    RECIPIENT_ARGS=(--age-recipient "$ENV_AGE_RECIPIENT")
elif [[ -n "$ENV_AGE_RECIPIENT_FILE" ]]; then
    RECIPIENT_ARGS=(--age-recipient-file "$ENV_AGE_RECIPIENT_FILE")
fi

MYSQL_SCRIPT="${SCRIPTS_DIR}/backup-docker.sh"
RESUME_SCRIPT="${SCRIPTS_DIR}/backup-resumes.sh"
OFFER_SCRIPT="${SCRIPTS_DIR}/backup-offer-letters.sh"

for s in "$MYSQL_SCRIPT" "$RESUME_SCRIPT" "$OFFER_SCRIPT"; do
    if [[ ! -x "$s" ]]; then
        log_err "Required backup script not found or not executable: $s"
        exit 1
    fi
done

PROJECT_ARGS=()
if [[ "$PROJECT_NAME_EXPLICIT" -eq 1 ]]; then
    PROJECT_ARGS=(--project-name "$PROJECT_NAME")
elif [[ -r "$ENV_FILE" ]]; then
    PARSED_PROJECT="$(backup_parse_env_key "$ENV_FILE" "COMPOSE_PROJECT_NAME")"
    if [[ -n "$PARSED_PROJECT" ]]; then
        PROJECT_NAME="$PARSED_PROJECT"
    fi
fi

log_info "Starting full PlaceTrack encrypted backup run (project=${PROJECT_NAME}, timestamp=${BACKUP_SET_TIMESTAMP}, dir=${BACKUP_DIR_REAL})..."

MYSQL_STATUS="PENDING"
RESUME_STATUS="PENDING"
OFFER_STATUS="PENDING"

if "$MYSQL_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --env-file "$ENV_FILE" ${PROJECT_ARGS[@]+"${PROJECT_ARGS[@]}"} --timestamp "$BACKUP_SET_TIMESTAMP" ${RECIPIENT_ARGS[@]+"${RECIPIENT_ARGS[@]}"}; then
    MYSQL_STATUS="SUCCESS"
else
    MYSQL_STATUS="FAILED"
    log_err "Summary: timestamp=${BACKUP_SET_TIMESTAMP}, mysql=${MYSQL_STATUS}, resumes=SKIPPED, offer_letters=SKIPPED"
    exit 1
fi

if "$RESUME_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --env-file "$ENV_FILE" ${PROJECT_ARGS[@]+"${PROJECT_ARGS[@]}"} --helper-image "$HELPER_IMAGE" --timestamp "$BACKUP_SET_TIMESTAMP" ${RECIPIENT_ARGS[@]+"${RECIPIENT_ARGS[@]}"}; then
    RESUME_STATUS="SUCCESS"
else
    RESUME_STATUS="FAILED"
    log_err "Summary: timestamp=${BACKUP_SET_TIMESTAMP}, mysql=${MYSQL_STATUS}, resumes=${RESUME_STATUS}, offer_letters=SKIPPED"
    exit 1
fi

if "$OFFER_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --env-file "$ENV_FILE" ${PROJECT_ARGS[@]+"${PROJECT_ARGS[@]}"} --helper-image "$HELPER_IMAGE" --timestamp "$BACKUP_SET_TIMESTAMP" ${RECIPIENT_ARGS[@]+"${RECIPIENT_ARGS[@]}"}; then
    OFFER_STATUS="SUCCESS"
else
    OFFER_STATUS="FAILED"
    log_err "Summary: timestamp=${BACKUP_SET_TIMESTAMP}, mysql=${MYSQL_STATUS}, resumes=${RESUME_STATUS}, offer_letters=${OFFER_STATUS}"
    exit 1
fi

log_info "Full backup completed successfully. Summary: timestamp=${BACKUP_SET_TIMESTAMP}, mysql=${MYSQL_STATUS}, resumes=${RESUME_STATUS}, offer_letters=${OFFER_STATUS}"
