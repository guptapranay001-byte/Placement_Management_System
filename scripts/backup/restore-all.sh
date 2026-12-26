#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
# shellcheck source=scripts/backup/backup-common.sh
source "${SCRIPT_DIR}/backup-common.sh"

SCRIPT_VERSION="1.0.0"
DEFAULT_PROJECT_NAME="placement_management_system_hcl"
DEFAULT_MYSQL_SERVICE="mysql"
DEFAULT_ENV_FILE="${HOME}/.config/placetrack/docker-test.env"
DEFAULT_BACKUP_DIR="${HOME}/Backups/placetrack"
DEFAULT_HELPER_IMAGE="alpine"
DEFAULT_BACKEND_IMAGE="placement_management_system_hcl-backend"

BACKUP_DIR="${PLACETRACK_BACKUP_DIR:-$DEFAULT_BACKUP_DIR}"
ENV_FILE="${PLACETRACK_DOCKER_ENV_FILE:-$DEFAULT_ENV_FILE}"
PROJECT_NAME="${COMPOSE_PROJECT_NAME:-$DEFAULT_PROJECT_NAME}"
MYSQL_SERVICE="${PLACETRACK_MYSQL_SERVICE:-$DEFAULT_MYSQL_SERVICE}"
HELPER_IMAGE="${PLACETRACK_HELPER_IMAGE:-$DEFAULT_HELPER_IMAGE}"
BACKEND_IMAGE="${PLACETRACK_BACKEND_IMAGE:-$DEFAULT_BACKEND_IMAGE}"
SCRIPTS_DIR="${PLACETRACK_BACKUP_SCRIPTS_DIR:-$SCRIPT_DIR}"
AGE_IDENTITY="${PLACETRACK_AGE_IDENTITY_FILE:-}"

SET_TIMESTAMP=""
MYSQL_BACKUP=""
RESUME_BACKUP=""
OFFER_BACKUP=""
TARGET_DB=""
TARGET_RESUME_VOL=""
TARGET_OFFER_VOL=""
CONFIRM_DB=""
CONFIRM_RESUME_VOL=""
CONFIRM_OFFER_VOL=""
APPLY_MODE=0
REPORT_FILE=""

usage() {
    cat <<EOF
PlaceTrack Coordinated Full-System Restore & Consistency Verification (v${SCRIPT_VERSION})

Usage: $(basename "$0") [OPTIONS]

Options:
  --backup-dir DIR             Backup directory outside the Git repo
  --set-timestamp UTC          Select matched backup set by UTC timestamp (YYYYMMDDTHHMMSSZ)
  --mysql-backup FILE          Explicit encrypted MySQL backup (.sql.gz.age)
  --resume-backup FILE         Explicit encrypted resume backup (.tar.gz.age)
  --offer-backup FILE          Explicit encrypted offer-letter backup (.tar.gz.age)
  --age-identity FILE          Operator age private identity file (mode 600 or 400)
  --target-db NAME             New isolated scratch MySQL database
  --target-resume-volume NAME  New isolated resume Docker volume
  --target-offer-volume NAME   New isolated offer-letter Docker volume
  --apply                      Execute full restore into isolated targets (default: verify-only)
  --confirm-db NAME            Required with --apply; must match --target-db
  --confirm-resume-volume NAME Required with --apply; must match --target-resume-volume
  --confirm-offer-volume NAME  Required with --apply; must match --target-offer-volume
  --env-file FILE              Docker Compose env file
  --project-name NAME          Docker Compose project name
  --helper-image IMG           Locally available helper image
  --backend-image IMG          Locally available backend image
  --scripts-dir DIR            Directory containing restore scripts
  --report-file FILE           Optional non-secret JSON recovery report path
  -h, --help                   Show this help message
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --backup-dir) [[ $# -ge 2 ]] || { log_err "--backup-dir requires a value"; exit 2; }; BACKUP_DIR="$2"; shift 2 ;;
        --set-timestamp) [[ $# -ge 2 ]] || { log_err "--set-timestamp requires a value"; exit 2; }; SET_TIMESTAMP="$2"; shift 2 ;;
        --mysql-backup) [[ $# -ge 2 ]] || { log_err "--mysql-backup requires a value"; exit 2; }; MYSQL_BACKUP="$2"; shift 2 ;;
        --resume-backup) [[ $# -ge 2 ]] || { log_err "--resume-backup requires a value"; exit 2; }; RESUME_BACKUP="$2"; shift 2 ;;
        --offer-backup) [[ $# -ge 2 ]] || { log_err "--offer-backup requires a value"; exit 2; }; OFFER_BACKUP="$2"; shift 2 ;;
        --age-identity) [[ $# -ge 2 ]] || { log_err "--age-identity requires a value"; exit 2; }; AGE_IDENTITY="$2"; shift 2 ;;
        --target-db) [[ $# -ge 2 ]] || { log_err "--target-db requires a value"; exit 2; }; TARGET_DB="$2"; shift 2 ;;
        --target-resume-volume) [[ $# -ge 2 ]] || { log_err "--target-resume-volume requires a value"; exit 2; }; TARGET_RESUME_VOL="$2"; shift 2 ;;
        --target-offer-volume) [[ $# -ge 2 ]] || { log_err "--target-offer-volume requires a value"; exit 2; }; TARGET_OFFER_VOL="$2"; shift 2 ;;
        --apply) APPLY_MODE=1; shift ;;
        --confirm-db) [[ $# -ge 2 ]] || { log_err "--confirm-db requires a value"; exit 2; }; CONFIRM_DB="$2"; shift 2 ;;
        --confirm-resume-volume) [[ $# -ge 2 ]] || { log_err "--confirm-resume-volume requires a value"; exit 2; }; CONFIRM_RESUME_VOL="$2"; shift 2 ;;
        --confirm-offer-volume) [[ $# -ge 2 ]] || { log_err "--confirm-offer-volume requires a value"; exit 2; }; CONFIRM_OFFER_VOL="$2"; shift 2 ;;
        --env-file) [[ $# -ge 2 ]] || { log_err "--env-file requires a value"; exit 2; }; ENV_FILE="$2"; shift 2 ;;
        --project-name) [[ $# -ge 2 ]] || { log_err "--project-name requires a value"; exit 2; }; PROJECT_NAME="$2"; shift 2 ;;
        --helper-image) [[ $# -ge 2 ]] || { log_err "--helper-image requires a value"; exit 2; }; HELPER_IMAGE="$2"; shift 2 ;;
        --backend-image) [[ $# -ge 2 ]] || { log_err "--backend-image requires a value"; exit 2; }; BACKEND_IMAGE="$2"; shift 2 ;;
        --scripts-dir) [[ $# -ge 2 ]] || { log_err "--scripts-dir requires a value"; exit 2; }; SCRIPTS_DIR="$2"; shift 2 ;;
        --report-file) [[ $# -ge 2 ]] || { log_err "--report-file requires a value"; exit 2; }; REPORT_FILE="$2"; shift 2 ;;
        -h|--help) usage; exit 0 ;;
        *) log_err "Unknown argument: $1"; usage >&2; exit 2 ;;
    esac
done

umask 077

if [[ ! "$PROJECT_NAME" =~ ^[a-zA-Z0-9._-]+$ ]]; then
    log_err "Invalid project name '$PROJECT_NAME'."
    exit 2
fi

RUN_UTC="$(date -u +%Y%m%dT%H%M%SZ)"
[[ -z "$TARGET_DB" ]] && TARGET_DB="placetrack_restore_test_${RUN_UTC}"
[[ -z "$TARGET_RESUME_VOL" ]] && TARGET_RESUME_VOL="${PROJECT_NAME}_resume_storage_restored_${RUN_UTC}"
[[ -z "$TARGET_OFFER_VOL" ]] && TARGET_OFFER_VOL="${PROJECT_NAME}_offer_letter_storage_restored_${RUN_UTC}"

if [[ ! "$TARGET_DB" =~ ^[a-zA-Z_][a-zA-Z0-9_]{0,63}$ ]]; then
    log_err "Invalid target database '$TARGET_DB'."
    exit 2
fi

case "$TARGET_DB" in
    placement_management|placement_management_docker|mysql|information_schema|performance_schema|sys)
        log_err "Refusing protected target database '$TARGET_DB'."
        exit 1
        ;;
esac

for tvol in "$TARGET_RESUME_VOL" "$TARGET_OFFER_VOL"; do
    if [[ ! "$tvol" =~ ^[a-zA-Z0-9][a-zA-Z0-9_.-]{1,127}$ ]]; then
        log_err "Invalid target volume '$tvol'."
        exit 2
    fi
    case "$tvol" in
        "${PROJECT_NAME}_resume_storage"|"${PROJECT_NAME}_offer_letter_storage"|"${PROJECT_NAME}_mysql_data"|resume_storage|offer_letter_storage|mysql_data)
            log_err "Refusing protected live volume '$tvol'."
            exit 1
            ;;
    esac
done

if [[ "$TARGET_RESUME_VOL" == "$TARGET_OFFER_VOL" ]]; then
    log_err "Resume and offer-letter target volumes must be distinct."
    exit 2
fi

if [[ "$APPLY_MODE" -eq 1 ]]; then
    if [[ "$CONFIRM_DB" != "$TARGET_DB" || "$CONFIRM_RESUME_VOL" != "$TARGET_RESUME_VOL" || "$CONFIRM_OFFER_VOL" != "$TARGET_OFFER_VOL" ]]; then
        log_err "--apply requires exact --confirm-db, --confirm-resume-volume, and --confirm-offer-volume matching targets."
        exit 2
    fi
fi

for tool in age gzip tar python3; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        log_err "$tool CLI is not available in PATH."
        exit 1
    fi
done
backup_init_sha256_mode

if [[ -z "$AGE_IDENTITY" || -L "$AGE_IDENTITY" || ! -f "$AGE_IDENTITY" || ! -r "$AGE_IDENTITY" ]]; then
    log_err "age identity file missing, symlinked, or unreadable."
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

if [[ "$BACKUP_DIR" =~ (^|/)\.\.(/|$) || -L "$BACKUP_DIR" || ! -d "$BACKUP_DIR" ]]; then
    log_err "Invalid, symlinked, or missing backup directory: $BACKUP_DIR"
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

RESTORE_DB_SCRIPT="${SCRIPTS_DIR}/restore-docker.sh"
RESTORE_RES_SCRIPT="${SCRIPTS_DIR}/restore-resumes.sh"
RESTORE_OFF_SCRIPT="${SCRIPTS_DIR}/restore-offer-letters.sh"
for s in "$RESTORE_DB_SCRIPT" "$RESTORE_RES_SCRIPT" "$RESTORE_OFF_SCRIPT"; do
    if [[ ! -x "$s" ]]; then
        log_err "Required restore script missing or not executable: $s"
        exit 1
    fi
done

# Acquire shared lock once and export token to child restore scripts
TMP_CONSISTENCY_DIR="$(mktemp -d)"
cleanup() {
    local exit_code=$?
    rm -rf "$TMP_CONSISTENCY_DIR"
    backup_release_shared_lock
    exit "$exit_code"
}
trap cleanup EXIT INT TERM

backup_acquire_shared_lock "$BACKUP_DIR_REAL" "restore-all"
export PLACETRACK_PARENT_LOCK_DIR="$SHARED_LOCK_DIR"
export PLACETRACK_PARENT_LOCK_TOKEN="$SHARED_LOCK_TOKEN"

# 1. Select matched backup set (exact UTC timestamp across all 3 types)
RESUME_VOL_PREFIX="${PROJECT_NAME}_resume_storage"
OFFER_VOL_PREFIX="${PROJECT_NAME}_offer_letter_storage"

if [[ -n "$MYSQL_BACKUP" || -n "$RESUME_BACKUP" || -n "$OFFER_BACKUP" ]]; then
    if [[ -z "$MYSQL_BACKUP" || -z "$RESUME_BACKUP" || -z "$OFFER_BACKUP" ]]; then
        log_err "Explicit backup selection requires all three: --mysql-backup, --resume-backup, and --offer-backup."
        exit 2
    fi
else
    if [[ -n "$SET_TIMESTAMP" ]]; then
        if [[ ! "$SET_TIMESTAMP" =~ ^[0-9]{8}T[0-9]{6}Z$ ]]; then
            log_err "Invalid --set-timestamp '$SET_TIMESTAMP' (expected YYYYMMDDTHHMMSSZ)."
            exit 2
        fi
    else
        shopt -s nullglob
        mysql_files=("${BACKUP_DIR_REAL}"/placement_management_docker_*.sql.gz.age)
        shopt -u nullglob
        for mf in $(printf '%s\n' "${mysql_files[@]+"${mysql_files[@]}"}" | sort -r); do
            mb="$(basename "$mf")"
            if [[ "$mb" =~ ^placement_management_docker_([0-9]{8}T[0-9]{6}Z)\.sql\.gz\.age$ ]]; then
                cand_ts="${BASH_REMATCH[1]}"
                cand_res="${BACKUP_DIR_REAL}/${RESUME_VOL_PREFIX}_${cand_ts}.tar.gz.age"
                cand_off="${BACKUP_DIR_REAL}/${OFFER_VOL_PREFIX}_${cand_ts}.tar.gz.age"
                cand_mf_man="${BACKUP_DIR_REAL}/placement_management_docker_${cand_ts}.manifest.json"
                cand_res_man="${BACKUP_DIR_REAL}/${RESUME_VOL_PREFIX}_${cand_ts}.manifest.json"
                cand_off_man="${BACKUP_DIR_REAL}/${OFFER_VOL_PREFIX}_${cand_ts}.manifest.json"
                set_complete=1
                for req_file in "$mf" "${mf}.sha256" "$cand_mf_man" \
                                "$cand_res" "${cand_res}.sha256" "$cand_res_man" \
                                "$cand_off" "${cand_off}.sha256" "$cand_off_man"; do
                    if [[ -L "$req_file" || ! -f "$req_file" || ! -s "$req_file" ]]; then
                        set_complete=0
                        break
                    fi
                done
                if [[ "$set_complete" -eq 1 ]]; then
                    SET_TIMESTAMP="$cand_ts"
                    break
                fi
            fi
        done
        if [[ -z "$SET_TIMESTAMP" ]]; then
            log_err "No complete matched backup set found in $BACKUP_DIR_REAL."
            exit 1
        fi
    fi
    MYSQL_BACKUP="${BACKUP_DIR_REAL}/placement_management_docker_${SET_TIMESTAMP}.sql.gz.age"
    RESUME_BACKUP="${BACKUP_DIR_REAL}/${RESUME_VOL_PREFIX}_${SET_TIMESTAMP}.tar.gz.age"
    OFFER_BACKUP="${BACKUP_DIR_REAL}/${OFFER_VOL_PREFIX}_${SET_TIMESTAMP}.tar.gz.age"
fi

# Verify all 3 backup files reside directly in BACKUP_DIR_REAL, are non-symlinks, and share exact timestamp
EXTRACTED_TS=()
for bfile in "$MYSQL_BACKUP" "$RESUME_BACKUP" "$OFFER_BACKUP"; do
    if [[ -L "$bfile" || ! -f "$bfile" || ! -s "$bfile" ]]; then
        log_err "Missing, symlinked, or empty backup component: $bfile"
        exit 1
    fi
    bparent="$(cd "$(dirname "$bfile")" && pwd -P)"
    if [[ "$bparent" != "$BACKUP_DIR_REAL" ]]; then
        log_err "All backup components must reside directly inside $BACKUP_DIR_REAL."
        exit 1
    fi
    bbase="$(basename "$bfile")"
    if [[ "$bbase" =~ _([0-9]{8}T[0-9]{6}Z)\.(sql|tar)\.gz\.age$ ]]; then
        EXTRACTED_TS+=("${BASH_REMATCH[1]}")
    else
        log_err "Invalid backup filename format: $bbase"
        exit 1
    fi
done

if [[ "${EXTRACTED_TS[0]}" != "${EXTRACTED_TS[1]}" || "${EXTRACTED_TS[0]}" != "${EXTRACTED_TS[2]}" ]]; then
    log_err "Timestamp mismatch across backup set (${EXTRACTED_TS[0]} vs ${EXTRACTED_TS[1]} vs ${EXTRACTED_TS[2]}); refusing uncoordinated restore."
    exit 1
fi
MATCHED_TS="${EXTRACTED_TS[0]}"

# 2-4. Run verify-only checks via all 3 child restore scripts
STAGE_VERIFY="FAILED"
STAGE_MYSQL="SKIPPED"
STAGE_RESUMES="SKIPPED"
STAGE_OFFERS="SKIPPED"
STAGE_CONSISTENCY="SKIPPED"
OVERALL_STATUS="FAILED"

write_report() {
    local rpath="$1"
    [[ -z "$rpath" ]] && return 0
    cat > "$rpath" <<EOF
{
  "script_version": "${SCRIPT_VERSION}",
  "run_utc": "${RUN_UTC}",
  "matched_timestamp_utc": "${MATCHED_TS}",
  "mode": "$([ "$APPLY_MODE" -eq 1 ] && echo "apply" || echo "verify-only")",
  "targets": {
    "database": "${TARGET_DB}",
    "resume_volume": "${TARGET_RESUME_VOL}",
    "offer_volume": "${TARGET_OFFER_VOL}"
  },
  "stages": {
    "verify": "${STAGE_VERIFY}",
    "mysql_restore": "${STAGE_MYSQL}",
    "resume_restore": "${STAGE_RESUMES}",
    "offer_restore": "${STAGE_OFFERS}",
    "consistency_check": "${STAGE_CONSISTENCY}"
  },
  "overall_status": "${OVERALL_STATUS}"
}
EOF
    chmod 600 "$rpath"
}

"$RESTORE_DB_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --backup-file "$MYSQL_BACKUP" --age-identity "$AGE_IDENTITY" --target-db "$TARGET_DB" --env-file "$ENV_FILE" --project-name "$PROJECT_NAME" --service "$MYSQL_SERVICE"
"$RESTORE_RES_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --backup-file "$RESUME_BACKUP" --age-identity "$AGE_IDENTITY" --target-volume "$TARGET_RESUME_VOL" --project-name "$PROJECT_NAME" --helper-image "$HELPER_IMAGE" --backend-image "$BACKEND_IMAGE"
"$RESTORE_OFF_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --backup-file "$OFFER_BACKUP" --age-identity "$AGE_IDENTITY" --target-volume "$TARGET_OFFER_VOL" --project-name "$PROJECT_NAME" --helper-image "$HELPER_IMAGE" --backend-image "$BACKEND_IMAGE"
STAGE_VERIFY="PASSED"

if [[ "$APPLY_MODE" -eq 0 ]]; then
    OVERALL_STATUS="VERIFY_ONLY"
    write_report "$REPORT_FILE"
    log_info "AUDIT: run=${RUN_UTC} matched_ts=${MATCHED_TS} verify=PASSED restore=VERIFY_ONLY targets=(${TARGET_DB}, ${TARGET_RESUME_VOL}, ${TARGET_OFFER_VOL})"
    exit 0
fi

# 5. Pre-flight isolation check for all 3 targets BEFORE any mutation
if ! command -v docker >/dev/null 2>&1; then
    log_err "docker CLI is not available in PATH."
    write_report "$REPORT_FILE"
    exit 1
fi
COMPOSE_FILE="${REPO_ROOT_REAL}/docker-compose.yml"
if [[ ! -r "$ENV_FILE" || ! -f "$COMPOSE_FILE" ]]; then
    log_err "Compose file or env file missing."
    write_report "$REPORT_FILE"
    exit 1
fi
CONTAINER_ID="$(docker compose -f "$COMPOSE_FILE" --project-name "$PROJECT_NAME" --env-file "$ENV_FILE" ps -q "$MYSQL_SERVICE" | head -n 1)"
if [[ -z "$CONTAINER_ID" ]]; then
    log_err "MySQL container not found for project '$PROJECT_NAME'."
    write_report "$REPORT_FILE"
    exit 1
fi
CONTAINER_STATE="$(docker inspect "$CONTAINER_ID" --format '{{.State.Running}} {{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}')"
if [[ "${CONTAINER_STATE%% *}" != "true" || "${CONTAINER_STATE#* }" != "healthy" ]]; then
    log_err "MySQL container '$CONTAINER_ID' is not running and healthy."
    write_report "$REPORT_FILE"
    exit 1
fi
DB_EXISTS="$(docker exec "$CONTAINER_ID" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -s -e "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name = '\''$1'\'';"' _ "$TARGET_DB")"
if [[ "$DB_EXISTS" != "0" ]]; then
    log_err "Refusing restore: target database '$TARGET_DB' already exists."
    write_report "$REPORT_FILE"
    exit 1
fi
for tvol in "$TARGET_RESUME_VOL" "$TARGET_OFFER_VOL"; do
    if [[ -n "$(docker volume ls --filter "name=^${tvol}$" --format '{{.Name}}')" ]]; then
        log_err "Refusing restore: target volume '$tvol' already exists."
        write_report "$REPORT_FILE"
        exit 1
    fi
done

# 6-8. Coordinated sequential restore (preserve restored targets on any failure)
if "$RESTORE_DB_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --backup-file "$MYSQL_BACKUP" --age-identity "$AGE_IDENTITY" --target-db "$TARGET_DB" --apply --confirm-restore "$TARGET_DB" --env-file "$ENV_FILE" --project-name "$PROJECT_NAME" --service "$MYSQL_SERVICE"; then
    STAGE_MYSQL="SUCCESS"
else
    STAGE_MYSQL="FAILED"
    write_report "$REPORT_FILE"
    exit 1
fi

if "$RESTORE_RES_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --backup-file "$RESUME_BACKUP" --age-identity "$AGE_IDENTITY" --target-volume "$TARGET_RESUME_VOL" --apply --confirm-restore "$TARGET_RESUME_VOL" --project-name "$PROJECT_NAME" --helper-image "$HELPER_IMAGE" --backend-image "$BACKEND_IMAGE"; then
    STAGE_RESUMES="SUCCESS"
else
    STAGE_RESUMES="FAILED"
    write_report "$REPORT_FILE"
    exit 1
fi

if "$RESTORE_OFF_SCRIPT" --backup-dir "$BACKUP_DIR_REAL" --backup-file "$OFFER_BACKUP" --age-identity "$AGE_IDENTITY" --target-volume "$TARGET_OFFER_VOL" --apply --confirm-restore "$TARGET_OFFER_VOL" --project-name "$PROJECT_NAME" --helper-image "$HELPER_IMAGE" --backend-image "$BACKEND_IMAGE"; then
    STAGE_OFFERS="SUCCESS"
else
    STAGE_OFFERS="FAILED"
    write_report "$REPORT_FILE"
    exit 1
fi

# 9. Cross-resource database-to-file consistency checks (strictly read-only)
RES_DB_LIST="${TMP_CONSISTENCY_DIR}/resumes_db.tsv"
OFF_DB_LIST="${TMP_CONSISTENCY_DIR}/offers_db.tsv"
RES_VOL_LIST="${TMP_CONSISTENCY_DIR}/resumes_vol.tsv"
OFF_VOL_LIST="${TMP_CONSISTENCY_DIR}/offers_vol.tsv"

docker exec "$CONTAINER_ID" sh -c \
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -B -e "SELECT id, storage_key FROM \`$1\`.resumes WHERE storage_key IS NOT NULL;"' _ "$TARGET_DB" > "$RES_DB_LIST"
docker exec "$CONTAINER_ID" sh -c \
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -B -e "SELECT id, offer_letter_storage_key FROM \`$1\`.offers WHERE offer_letter_storage_key IS NOT NULL;"' _ "$TARGET_DB" > "$OFF_DB_LIST"

docker run --rm --pull=never --network none -v "${TARGET_RESUME_VOL}:/source:ro" "$HELPER_IMAGE" \
    sh -c 'cd /source && find . -mindepth 1 \( -type f -printf "f\t%P\n" -o -type l -printf "l\t%P\n" \) 2>/dev/null || find . -mindepth 1 -exec sh -c '\''for p; do rel="${p#./}"; if [ -L "$p" ]; then printf "l\t%s\n" "$rel"; elif [ -f "$p" ]; then printf "f\t%s\n" "$rel"; fi; done'\'' _ {} +' > "$RES_VOL_LIST"

docker run --rm --pull=never --network none -v "${TARGET_OFFER_VOL}:/source:ro" "$HELPER_IMAGE" \
    sh -c 'cd /source && find . -mindepth 1 \( -type f -printf "f\t%P\n" -o -type l -printf "l\t%P\n" \) 2>/dev/null || find . -mindepth 1 -exec sh -c '\''for p; do rel="${p#./}"; if [ -L "$p" ]; then printf "l\t%s\n" "$rel"; elif [ -f "$p" ]; then printf "f\t%s\n" "$rel"; fi; done'\'' _ {} +' > "$OFF_VOL_LIST"

if python3 - "$RES_DB_LIST" "$RES_VOL_LIST" "$OFF_DB_LIST" "$OFF_VOL_LIST" <<'PY'
import sys

def check_pair(label, db_path, vol_path):
    errors = []
    vol_files = set()
    symlinks = []
    with open(vol_path, "r", encoding="utf-8") as vf:
        for line in vf:
            line = line.rstrip("\n")
            if not line:
                continue
            ftype, rel = line.split("\t", 1)
            rel = rel.lstrip("./")
            if ftype == "l":
                symlinks.append(rel)
            elif ftype == "f":
                vol_files.add(rel)

    if symlinks:
        errors.append(f"{label}: symlinks detected in volume: {symlinks}")

    referenced = set()
    missing_ids = []
    traversal_ids = []
    with open(db_path, "r", encoding="utf-8") as df:
        for line in df:
            line = line.rstrip("\n")
            if not line:
                continue
            rec_id, key = line.split("\t", 1)
            if key.startswith("/") or ".." in key.split("/") or "\\" in key:
                traversal_ids.append(rec_id)
                continue
            norm = key.lstrip("./")
            referenced.add(norm)
            if norm not in vol_files:
                missing_ids.append(rec_id)

    orphans = sorted(vol_files - referenced)
    if traversal_ids:
        errors.append(f"{label}: path-traversal storage_key in record IDs: {traversal_ids}")
    if missing_ids:
        errors.append(f"{label}: missing files for record IDs: {missing_ids}")
    if orphans:
        errors.append(f"{label}: orphaned volume files ({len(orphans)}): {orphans}")

    print(f"CONSISTENCY {label}: db_records={len(referenced) + len(traversal_ids)} vol_files={len(vol_files)} missing={len(missing_ids)} orphans={len(orphans)} symlinks={len(symlinks)} traversal={len(traversal_ids)}")
    return errors

all_errors = []
all_errors.extend(check_pair("resumes", sys.argv[1], sys.argv[2]))
all_errors.extend(check_pair("offers", sys.argv[3], sys.argv[4]))
if all_errors:
    for e in all_errors:
        print("ERROR:", e, file=sys.stderr)
    sys.exit(1)
PY
then
    STAGE_CONSISTENCY="PASSED"
    OVERALL_STATUS="SUCCESS"
    write_report "$REPORT_FILE"
    log_info "AUDIT: run=${RUN_UTC} matched_ts=${MATCHED_TS} restore=SUCCESS consistency=PASSED targets=(${TARGET_DB}, ${TARGET_RESUME_VOL}, ${TARGET_OFFER_VOL})"
else
    STAGE_CONSISTENCY="FAILED"
    OVERALL_STATUS="FAILED"
    write_report "$REPORT_FILE"
    log_err "AUDIT: run=${RUN_UTC} matched_ts=${MATCHED_TS} restore=INCOMPLETE consistency=FAILED targets=(${TARGET_DB}, ${TARGET_RESUME_VOL}, ${TARGET_OFFER_VOL})"
    exit 1
fi
