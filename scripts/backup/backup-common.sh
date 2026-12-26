#!/usr/bin/env bash
# Shared safety, path-validation, checksum, and age-encryption helpers for PlaceTrack backups.

log_info() {
    printf '[%s] INFO: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

log_err() {
    printf '[%s] ERROR: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*" >&2
}

backup_init_sha256_mode() {
    if command -v sha256sum >/dev/null 2>&1; then
        SHA256_MODE="sha256sum"
    elif command -v shasum >/dev/null 2>&1; then
        SHA256_MODE="shasum"
    else
        log_err "Neither sha256sum nor shasum is available."
        return 1
    fi
}

backup_read_recipient_file() {
    local recipient_file="$1"
    if [[ -z "$recipient_file" || ! -f "$recipient_file" || ! -r "$recipient_file" ]]; then
        log_err "age recipient file not found or unreadable: ${recipient_file:-<empty>}"
        return 1
    fi
    local found=""
    while IFS= read -r line || [[ -n "$line" ]]; do
        line="${line#"${line%%[![:space:]]*}"}"
        line="${line%"${line##*[![:space:]]}"}"
        [[ -z "$line" || "$line" == \#* ]] && continue
        found="$line"
        break
    done < "$recipient_file"
    if [[ -z "$found" ]]; then
        log_err "age recipient file is empty: $recipient_file"
        return 1
    fi
    printf '%s' "$found"
}

backup_require_age_and_recipient() {
    local cli_recip_set="${1:-0}"
    local cli_recip="${2:-}"
    local cli_file_set="${3:-0}"
    local cli_file="${4:-}"
    local env_recip="${5:-}"
    local env_file="${6:-}"
    local recipient=""

    if ! command -v age >/dev/null 2>&1; then
        log_err "age CLI is not available in PATH (refusing unencrypted fallback)."
        return 1
    fi

    if [[ "$cli_recip_set" -eq 1 && "$cli_file_set" -eq 1 ]]; then
        log_err "Ambiguous age configuration: specify either --age-recipient or --age-recipient-file, not both."
        return 1
    elif [[ "$cli_recip_set" -eq 1 ]]; then
        recipient="$cli_recip"
    elif [[ "$cli_file_set" -eq 1 ]]; then
        recipient="$(backup_read_recipient_file "$cli_file")"
    elif [[ -n "$env_recip" && -n "$env_file" ]]; then
        log_err "Ambiguous age configuration: specify either PLACETRACK_AGE_RECIPIENT or PLACETRACK_AGE_RECIPIENT_FILE, not both."
        return 1
    elif [[ -n "$env_recip" ]]; then
        recipient="$env_recip"
    elif [[ -n "$env_file" ]]; then
        recipient="$(backup_read_recipient_file "$env_file")"
    fi

    if [[ -z "$recipient" ]]; then
        log_err "No age recipient public key configured (set --age-recipient / PLACETRACK_AGE_RECIPIENT or --age-recipient-file / PLACETRACK_AGE_RECIPIENT_FILE)."
        return 1
    fi

    if [[ "$recipient" == AGE-SECRET-KEY-* ]]; then
        log_err "Refusing private key in recipient configuration; provide a public age1... recipient key."
        return 1
    fi

    local is_valid_recipient=0
    if [[ "$recipient" =~ ^age1[0-9a-z]{58}$ ]]; then
        is_valid_recipient=1
    elif [[ "$recipient" == age1pq1* && ${#recipient} -eq 1959 && "${recipient#age1pq1}" =~ ^[qpzry9x8gf2tvdw0s3jn54khce6mua7l]+$ ]]; then
        is_valid_recipient=1
    fi

    if [[ "$is_valid_recipient" -ne 1 ]]; then
        log_err "Invalid age recipient public key format (expected age1... or age1pq1... Bech32 public key)."
        return 1
    fi

    RESOLVED_AGE_RECIPIENT="$recipient"
}

backup_parse_env_key() {
    local env_file="$1"
    local key_name="$2"
    local line=""
    local raw_val=""
    local parsed=""

    while IFS= read -r line || [[ -n "$line" ]]; do
        line="${line#"${line%%[![:space:]]*}"}"
        [[ -z "$line" || "$line" == \#* ]] && continue
        if [[ "$line" == export\ * ]]; then
            line="${line#export }"
            line="${line#"${line%%[![:space:]]*}"}"
        fi
        if [[ "$line" =~ ^${key_name}=(.*)$ ]]; then
            raw_val="${BASH_REMATCH[1]}"
            if [[ "$raw_val" =~ ^\"([^\"]*)\" ]]; then
                parsed="${BASH_REMATCH[1]}"
            elif [[ "$raw_val" =~ ^\'([^\']*)\' ]]; then
                parsed="${BASH_REMATCH[1]}"
            else
                raw_val="${raw_val%%#*}"
                parsed="${raw_val%"${raw_val##*[![:space:]]}"}"
            fi
        fi
    done < "$env_file"

    printf '%s' "$parsed"
}

backup_resolve_physical_target() {
    local target="$1"
    if [[ "$target" != /* ]]; then
        target="${PWD}/${target}"
    fi
    local suffix=""
    local probe="$target"
    while [[ ! -d "$probe" ]]; do
        local base
        base="$(basename "$probe")"
        suffix="/${base}${suffix}"
        local parent
        parent="$(dirname "$probe")"
        if [[ "$parent" == "$probe" ]]; then
            break
        fi
        probe="$parent"
    done
    local real_base
    real_base="$(cd "$probe" && pwd -P)"
    printf '%s%s\n' "$real_base" "$suffix"
}

backup_prepare_dir_outside_repo() {
    local backup_dir="$1"
    local repo_root_real="$2"

    if [[ "$backup_dir" =~ (^|/)\.\.(/|$) ]]; then
        log_err "Refusing backup directory containing '..' path segments: $backup_dir"
        return 1
    fi

    local target_real
    target_real="$(backup_resolve_physical_target "$backup_dir")"

    case "$target_real" in
        "$repo_root_real"|"$repo_root_real"/*)
            log_err "Refusing to store backups inside the Git repository ($repo_root_real)."
            return 1
            ;;
    esac

    mkdir -p "$backup_dir"
    chmod 700 "$backup_dir"
    BACKUP_DIR_REAL="$(cd "$backup_dir" && pwd -P)"
}

backup_write_and_verify_sha256() {
    local backup_dir_real="$1"
    local artifact_path="$2"
    local sha_path="$3"
    local base_name
    base_name="$(basename "$artifact_path")"
    local sha_base
    sha_base="$(basename "$sha_path")"

    if [[ "$SHA256_MODE" == "sha256sum" ]]; then
        (cd "$backup_dir_real" && sha256sum "$base_name" > "$sha_base")
        (cd "$backup_dir_real" && sha256sum -c "$sha_base" >/dev/null)
    else
        (cd "$backup_dir_real" && shasum -a 256 "$base_name" > "$sha_base")
        (cd "$backup_dir_real" && shasum -a 256 -c "$sha_base" >/dev/null)
    fi
    chmod 600 "$sha_path"
    RESOLVED_CHECKSUM="$(awk '{print $1}' "$sha_path")"
}

SHARED_LOCK_DIR=""
SHARED_LOCK_TOKEN=""
SHARED_LOCK_OWNED=0

backup_acquire_shared_lock() {
    local backup_dir_real="$1"
    local operation_name="$2"
    SHARED_LOCK_DIR="${backup_dir_real}/.placetrack-backup.lock"
    SHARED_LOCK_OWNED=0
    SHARED_LOCK_TOKEN=""

    local parent_dir="${PLACETRACK_PARENT_LOCK_DIR:-}"
    local parent_token="${PLACETRACK_PARENT_LOCK_TOKEN:-}"
    if [[ -n "$parent_dir" && -n "$parent_token" && "$parent_dir" == "$SHARED_LOCK_DIR" && -d "$SHARED_LOCK_DIR" && -r "${SHARED_LOCK_DIR}/token" ]]; then
        local active_token
        active_token="$(head -n 1 "${SHARED_LOCK_DIR}/token" 2>/dev/null || true)"
        if [[ -n "$active_token" && "$active_token" == "$parent_token" ]]; then
            return 0
        fi
    fi

    if ! mkdir "$SHARED_LOCK_DIR" 2>/dev/null; then
        local lock_pid=""
        local lock_op=""
        [[ -r "${SHARED_LOCK_DIR}/pid" ]] && lock_pid="$(head -n 1 "${SHARED_LOCK_DIR}/pid" 2>/dev/null || true)"
        [[ -r "${SHARED_LOCK_DIR}/operation" ]] && lock_op="$(head -n 1 "${SHARED_LOCK_DIR}/operation" 2>/dev/null || true)"
        log_err "Another backup or cleanup operation is already running (lock=$SHARED_LOCK_DIR, op=${lock_op:-unknown}, pid=${lock_pid:-unknown})."
        return 1
    fi

    SHARED_LOCK_TOKEN="${$}-$(date -u +%s)-${RANDOM:-0}"
    SHARED_LOCK_OWNED=1
    printf '%s\n' "$$" > "${SHARED_LOCK_DIR}/pid"
    printf '%s\n' "$operation_name" > "${SHARED_LOCK_DIR}/operation"
    printf '%s\n' "$SHARED_LOCK_TOKEN" > "${SHARED_LOCK_DIR}/token"
}

backup_release_shared_lock() {
    if [[ "$SHARED_LOCK_OWNED" -eq 1 && -n "$SHARED_LOCK_DIR" && -d "$SHARED_LOCK_DIR" && -r "${SHARED_LOCK_DIR}/token" ]]; then
        local active_token
        active_token="$(head -n 1 "${SHARED_LOCK_DIR}/token" 2>/dev/null || true)"
        if [[ "$active_token" == "$SHARED_LOCK_TOKEN" ]]; then
            rm -rf "$SHARED_LOCK_DIR"
        fi
    fi
    SHARED_LOCK_OWNED=0
}

backup_resolve_timestamp() {
    local override="${1:-}"
    if [[ -n "$override" ]]; then
        if [[ ! "$override" =~ ^[0-9]{8}T[0-9]{6}Z$ ]]; then
            log_err "Invalid UTC timestamp '$override': expected YYYYMMDDTHHMMSSZ."
            return 2
        fi
        RESOLVED_TIMESTAMP_UTC="$override"
    else
        RESOLVED_TIMESTAMP_UTC="$(date -u +%Y%m%dT%H%M%SZ)"
    fi
}
