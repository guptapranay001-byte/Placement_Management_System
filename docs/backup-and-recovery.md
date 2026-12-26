# PlaceTrack Docker Database Backup Runbook (Phase 8B.2)

## Prerequisites

- Docker and Docker Compose v2 available in `PATH`.
- Running and healthy `mysql` service in the `placement_management_system_hcl` Compose project.
- External Compose environment file at `~/.config/placetrack/docker-test.env` (mode `600`) with `MYSQL_DATABASE=placement_management_docker`.
- Standard POSIX utilities: `gzip`, and `shasum` (macOS) or `sha256sum` (Linux).

## Why Host `placement_management` Is Excluded

`scripts/backup/backup-docker.sh` targets **only** the isolated Docker database `placement_management_docker` inside the `mysql` Compose container. It validates `MYSQL_DATABASE` in both the env file and the running container, and refuses to execute if the database name differs, preventing accidental reads or interference with the host MySQL database `placement_management`.

## Configuration

| Variable | CLI Flag | Default |
|---|---|---|
| `PLACETRACK_BACKUP_DIR` | `--backup-dir` | `~/Backups/placetrack` |
| `PLACETRACK_DOCKER_ENV_FILE` | `--env-file` | `~/.config/placetrack/docker-test.env` |
| `COMPOSE_PROJECT_NAME` | `--project-name` | `placement_management_system_hcl` |
| `PLACETRACK_MYSQL_SERVICE` | `--service` | `mysql` |
| `PLACETRACK_BACKUP_GZIP_LEVEL` | — | `9` |

Backups must always be written outside the Git repository; the script aborts if the target directory is inside the repository tree.

## Manual Backup Execution

```bash
./scripts/backup/backup-docker.sh
```

Or with an explicit external destination:

```bash
./scripts/backup/backup-docker.sh --backup-dir ~/Backups/placetrack --env-file ~/.config/placetrack/docker-test.env
```

## Output Artifacts

Each run creates three `chmod 600` files in `~/Backups/placetrack` (UTC timestamp `YYYYMMDDTHHMMSSZ`):

- `placement_management_docker_<UTC>.sql.gz` — compressed InnoDB-consistent logical dump (`--single-transaction --quick --no-tablespaces --routines --triggers --hex-blob --set-gtid-purged=OFF`)
- `placement_management_docker_<UTC>.sql.gz.sha256` — SHA-256 checksum
- `placement_management_docker_<UTC>.manifest.json` — non-secret metadata (timestamp, database name, filename, byte size, SHA-256 checksum, mysqldump options, script version)

## Checksum Verification

```bash
cd ~/Backups/placetrack
shasum -a 256 -c placement_management_docker_<UTC>.sql.gz.sha256
gzip -t placement_management_docker_<UTC>.sql.gz
```

> **Note:** Restore procedures and restore verification drills will be documented and implemented in a later Phase 8B step.

---

# PlaceTrack Resume-Storage Volume Backup (Phase 8B.3)

## Volume Details

- **Docker volume name:** `placement_management_system_hcl_resume_storage`
- **Backend container mount path:** `/app/storage/resumes` (`RESUME_STORAGE_DIR`)
- **Mount mode during backup:** Read-only (`:ro`) via a temporary `--rm --pull=never --network none` helper container.
- **Helper image (`--helper-image` / `PLACETRACK_HELPER_IMAGE`):** Defaults to `alpine` (a floating tag). For operational use, explicitly configure a locally available, pinned image (e.g., `placement_management_system_hcl-frontend` or an `@sha256:`-pinned image); the script uses `--pull=never` and aborts if the image is not present locally.
- **Env file (`--env-file` / `PLACETRACK_DOCKER_ENV_FILE`):** Optional; when provided, `COMPOSE_PROJECT_NAME` is parsed safely without shell execution (if `--project-name` is not explicitly set).

## Manual Backup Execution

```bash
./scripts/backup/backup-resumes.sh
```

Or with an explicit external destination and local helper image:

```bash
./scripts/backup/backup-resumes.sh --backup-dir ~/Backups/placetrack --helper-image placement_management_system_hcl-frontend
```

## Output Artifacts & Verification

Each run writes three `chmod 600` files in `~/Backups/placetrack`:

- `placement_management_system_hcl_resume_storage_<UTC>.tar.gz`
- `placement_management_system_hcl_resume_storage_<UTC>.tar.gz.sha256`
- `placement_management_system_hcl_resume_storage_<UTC>.manifest.json`

Verify checksum and archive integrity:

```bash
cd ~/Backups/placetrack
shasum -a 256 -c placement_management_system_hcl_resume_storage_<UTC>.tar.gz.sha256
tar -tzf placement_management_system_hcl_resume_storage_<UTC>.tar.gz >/dev/null
```

## Consistency & Restore Limitations

- **Filesystem snapshot only:** `backup-resumes.sh` captures a point-in-time filesystem snapshot of `placement_management_system_hcl_resume_storage` and is **not** transactionally synchronized with MySQL (`resumes` table) writes unless application uploads are quiesced.
- **Restore not yet implemented:** Volume restore procedures and drills will be added in a subsequent Phase 8B step.

---

# PlaceTrack Offer-Letter Storage Volume Backup (Phase 8B.4)

## Volume Details

- **Docker volume name:** `placement_management_system_hcl_offer_letter_storage`
- **Backend container mount path:** `/app/storage/offer-letters` (`OFFER_LETTER_STORAGE_DIR`)
- **Mount mode during backup:** Read-only (`:ro`) via a temporary `--rm --pull=never --network none` helper container.
- **Helper image (`--helper-image` / `PLACETRACK_HELPER_IMAGE`):** Defaults to `alpine` (floating tag); for operational use, explicitly pass a locally available pinned image (e.g., `placement_management_system_hcl-frontend` or an `@sha256:`-pinned image).
- **Env file (`--env-file` / `PLACETRACK_DOCKER_ENV_FILE`):** Optional; safely parses `COMPOSE_PROJECT_NAME` without shell execution when `--project-name` is not explicitly set.

## Manual Backup Execution

```bash
./scripts/backup/backup-offer-letters.sh --backup-dir ~/Backups/placetrack --helper-image placement_management_system_hcl-frontend
```

## Output Artifacts & Verification

Each run writes three `chmod 600` files in `~/Backups/placetrack`:

- `placement_management_system_hcl_offer_letter_storage_<UTC>.tar.gz`
- `placement_management_system_hcl_offer_letter_storage_<UTC>.tar.gz.sha256`
- `placement_management_system_hcl_offer_letter_storage_<UTC>.manifest.json`

Verify checksum and archive integrity:

```bash
cd ~/Backups/placetrack
shasum -a 256 -c placement_management_system_hcl_offer_letter_storage_<UTC>.tar.gz.sha256
tar -tzf placement_management_system_hcl_offer_letter_storage_<UTC>.tar.gz >/dev/null
```

## Consistency & Restore Limitations

- **Filesystem snapshot only:** `backup-offer-letters.sh` captures a point-in-time filesystem snapshot of `placement_management_system_hcl_offer_letter_storage` and is **not** transactionally synchronized with MySQL (`offers` table) writes unless application uploads are quiesced.
- **Restore not yet implemented:** Offer-letter volume restore procedures and drills will be added in a subsequent Phase 8B step.

---

# PlaceTrack Backup Encryption & Integrity (Phase 8B.5)

## Encryption Architecture

All three backup scripts (`backup-docker.sh`, `backup-resumes.sh`, and `backup-offer-letters.sh`) stream compressed backup data directly into `age` public-key encryption via `scripts/backup/backup-common.sh`. No plaintext `.sql.gz` or `.tar.gz` file is written to disk as a completed backup artifact, and the scripts refuse to fall back to unencrypted output.

## Key Generation & Recipient Configuration

Generate an `age` keypair on an offline/operator workstation (never inside the repository):

```bash
mkdir -p ~/.config/placetrack && chmod 700 ~/.config/placetrack
age-keygen -o ~/.config/placetrack/backup-identity.key
chmod 600 ~/.config/placetrack/backup-identity.key
```

Extract only the public `age1...` recipient key for automated backups:

```bash
age-keygen -y ~/.config/placetrack/backup-identity.key > ~/.config/placetrack/backup-recipient.pub
chmod 600 ~/.config/placetrack/backup-recipient.pub
```

Configure backups using either `--age-recipient <age1...>` / `PLACETRACK_AGE_RECIPIENT` or `--age-recipient-file ~/.config/placetrack/backup-recipient.pub` / `PLACETRACK_AGE_RECIPIENT_FILE`.

### Private-Key Storage & Key-Loss Consequences

- **Never** store `backup-identity.key` in the Git repository, Docker images, or alongside the backup archives on the same disk without separate off-site custody.
- **Key-loss consequence:** `age` public-key encryption has no backdoor or escrow. If the private identity key is lost, all `.age` backups encrypted to that key are **permanently unrecoverable**.

## Encrypted Output Format

- MySQL: `placement_management_docker_<UTC>.sql.gz.age` (+ `.sha256`, `.manifest.json`)
- Resumes: `placement_management_system_hcl_resume_storage_<UTC>.tar.gz.age` (+ `.sha256`, `.manifest.json`)
- Offer letters: `placement_management_system_hcl_offer_letter_storage_<UTC>.tar.gz.age` (+ `.sha256`, `.manifest.json`)

## Integrity vs. Decryption Verification

1. **Encrypted artifact integrity (automated at backup time):** Verifies the `.age` file has not been corrupted or altered since creation:
   ```bash
   shasum -a 256 -c <artifact>.age.sha256
   ```
   *(Checksum verification proves ciphertext integrity only — it does **not** prove you possess the matching private key or that decryption will succeed.)*
2. **Decryption & archive integrity verification (requires the private key):**
   ```bash
   age -d -i ~/.config/placetrack/backup-identity.key <artifact>.sql.gz.age | gzip -t
   age -d -i ~/.config/placetrack/backup-identity.key <artifact>.tar.gz.age | tar -tzf - >/dev/null
   ```

> **Note:** Full restore scripts and restore verification drills remain a later Phase 8B step.

---

# PlaceTrack Orchestration, Retention & Scheduling (Phase 8B.6)

## Full Backup Orchestration (`backup-all.sh`)

Runs the three encrypted backup scripts sequentially (`backup-docker.sh` → `backup-resumes.sh` → `backup-offer-letters.sh`) under a shared atomic lock, stopping immediately if any step fails:

```bash
./scripts/backup/backup-all.sh \
  --backup-dir ~/Backups/placetrack \
  --env-file ~/.config/placetrack/docker-test.env \
  --age-recipient-file ~/.config/placetrack/backup-recipient.pub \
  --helper-image placement_management_system_hcl-frontend
```

### Shared Locking Architecture

All backup scripts (`backup-all.sh`, `backup-docker.sh`, `backup-resumes.sh`, `backup-offer-letters.sh`) and `cleanup-old-backups.sh` coordinate through a single atomic `mkdir` lock at `<backup-dir>/.placetrack-backup.lock` containing `pid`, `operation`, and a unique ownership `token`:
- Cleanup cannot run while any full or individual backup is active, and backups cannot start during cleanup.
- `backup-all.sh` passes `PLACETRACK_PARENT_LOCK_DIR` and `PLACETRACK_PARENT_LOCK_TOKEN` to its three child scripts so they inherit the parent's lock without deadlocking.
- Processes only release `.placetrack-backup.lock` when their own `SHARED_LOCK_OWNED=1` and `token` match.

### Partial Deletion & Orphaned Companion Files

During `--apply`, `cleanup-old-backups.sh` always deletes the primary `.age` artifact **first**, followed by `.sha256` and `.manifest.json`. If an interruption leaves an orphaned `.sha256` or `.manifest.json` without its `.age` file, `cleanup-old-backups.sh` logs `INCOMPLETE DELETION` and will **not** automatically delete orphaned files on later runs. Inspect and remove verified orphans manually:

```bash
ls -la ~/Backups/placetrack
# Confirm the matching *.age file no longer exists before removing orphaned *.sha256 or *.manifest.json
```

## Retention Policy (`cleanup-old-backups.sh`)

Retention is evaluated **per backup type** (`mysql`, `resume_volume`, `offer_letter_volume`) using UTC `YYYYMMDDTHHMMSSZ` timestamps:
- **Daily:** Keeps the newest valid backup set per UTC calendar day for the latest **7** days.
- **Weekly:** Keeps the newest valid backup set per ISO week (`YYYY-Www`) for the latest **4** weeks.
- **Monthly:** Keeps the newest valid backup set per month (`YYYY-MM`) for the latest **12** months.

Only complete, checksum-verified, manifest-verified `.age` sets are eligible for pruning. Incomplete sets, checksum/manifest mismatches, symlinks, plaintext `.sql.gz`/`.tar.gz` files, and unknown files are always preserved.

```bash
# Dry-run (default, deletes nothing):
./scripts/backup/cleanup-old-backups.sh --backup-dir ~/Backups/placetrack

# Apply retention pruning:
./scripts/backup/cleanup-old-backups.sh --backup-dir ~/Backups/placetrack --apply
```

> **Important:** Local retention pruning is **not** an offsite backup. For disaster recovery against host disk loss, copy encrypted `.age`, `.sha256`, and `.manifest.json` artifacts to separate off-host/offsite storage.

## macOS Weekly Scheduling (`LaunchAgent`, Sundays 02:00 Local Time)

A template LaunchAgent is provided at `scripts/backup/com.placetrack.backup.plist` (not installed automatically), configured to run **weekly every Sunday at 02:00 AM local time** (`Weekday=0`, `Hour=2`, `Minute=0`, `RunAtLoad=false`). This weekly cadence is intended for the current development period. Logs are written outside the repository to `~/Library/Logs/placetrack/backup.stdout.log` and `backup.stderr.log`.

**Manual installation:**

```bash
mkdir -p ~/Library/Logs/placetrack ~/Library/LaunchAgents
sed -e "s|__REPO_ROOT__|$(pwd)|g" -e "s|__HOME__|$HOME|g" \
  scripts/backup/com.placetrack.backup.plist > ~/Library/LaunchAgents/com.placetrack.backup.plist
launchctl bootstrap "gui/$(id -u)" ~/Library/LaunchAgents/com.placetrack.backup.plist
```

**Manual removal:**

```bash
launchctl bootout "gui/$(id -u)/com.placetrack.backup"
rm -f ~/Library/LaunchAgents/com.placetrack.backup.plist
```

### Automated Backup Monitoring & Limitations

- **No built-in failure alerts:** macOS `launchd` does **not** send email, Slack, or push notifications when a scheduled backup job fails.
- **Required log monitoring:** Operators must monitor both log files outside the repository:
  - `~/Library/Logs/placetrack/backup.stdout.log`
  - `~/Library/Logs/placetrack/backup.stderr.log`
- **Docker Desktop & macOS wakefulness:** Docker Desktop (with the `placement_management_system_hcl` stack running) must be running on Sundays at `02:00` local time, and the Mac must be awake for the scheduled Sunday `02:00` job to execute as expected.
- **Missed schedule behavior:** Missed `StartCalendarInterval` runs (for example, while the Mac is asleep or powered off) must **not** be assumed to execute immediately upon wake.
- **Job invocation vs. full-set success:** A successful `launchd` job invocation (or `launchctl` last-run entry) does **not** guarantee all three backup components succeeded—verify that `backup.stdout.log` ends with `Full backup completed successfully. Summary: timestamp=..., mysql=SUCCESS, resumes=SUCCESS, offer_letters=SUCCESS` and that no errors were written to `backup.stderr.log`.
- **Inspecting logs & verifying the latest complete backup set:**

```bash
tail -n 50 ~/Library/Logs/placetrack/backup.stdout.log ~/Library/Logs/placetrack/backup.stderr.log

./scripts/backup/restore-all.sh \
  --backup-dir ~/Backups/placetrack \
  --age-identity ~/.config/placetrack/backup-identity.key \
  --env-file ~/.config/placetrack/docker-test.env \
  --helper-image placement_management_system_hcl-frontend
```

---

# PlaceTrack MySQL Scratch Restore & Verification (Phase 8B.7a)

## Verification-Only Mode (Default)

`scripts/backup/restore-docker.sh` runs in **verify-only** mode by default (manifest validation, SHA-256 checksum verification, `age` streaming decryption, `gzip -t`, and SQL structure verification without writing plaintext SQL to disk or touching MySQL):

```bash
./scripts/backup/restore-docker.sh \
  --backup-dir ~/Backups/placetrack \
  --age-identity ~/.config/placetrack/backup-identity.key
```

## Isolated Scratch Database Restore

Restoring creates a **new** isolated scratch database (default `placetrack_restore_test_<UTC_TIMESTAMP>`) inside the Docker `mysql` container and requires both `--apply` and `--confirm-restore <target-db>`:

```bash
./scripts/backup/restore-docker.sh \
  --backup-dir ~/Backups/placetrack \
  --env-file ~/.config/placetrack/docker-test.env \
  --age-identity ~/.config/placetrack/backup-identity.key \
  --target-db placetrack_restore_test_20261226T020000Z \
  --apply \
  --confirm-restore placetrack_restore_test_20261226T020000Z
```

### Privilege & Safety Notes

- **Privileges:** The least-privilege `MYSQL_USER` only has privileges on `placement_management_docker`, so scratch database creation (`CREATE DATABASE`) and import execute inside the container using `MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot`.
- **Host & live DB protection:** `placement_management`, `placement_management_docker`, and MySQL system schemas are unconditionally rejected. Existing databases are never overwritten.
- **Checkpoint note:** A pre-restore checkpoint is unnecessary when restoring into a brand-new empty scratch database, but will be mandatory before any future live-overwrite workflow.
- **Failure investigation:** If a scratch restore fails mid-import, the partially populated scratch database is preserved for operator inspection rather than dropped automatically.
- **Limitations:** Volume restores (`restore-resumes.sh`, `restore-offer-letters.sh`) and full coordinated `restore-all.sh` are scheduled for Phase 8B.7b–8B.7c.

---

# PlaceTrack Resume & Offer-Letter Volume Restore (Phase 8B.7b)

## Verification-Only & Isolated Volume Restore

Both `scripts/backup/restore-resumes.sh` (expected structure `student-<studentId>/<uuid>.pdf`) and `scripts/backup/restore-offer-letters.sh` (expected structure `offer-<offerId>/<uuid>.pdf`) default to **verify-only** mode, inspecting manifest, SHA-256, `gzip -t`, and TAR members (rejecting absolute paths, `..` traversal, symlinks, hardlinks, and unexpected paths) without writing plaintext archives to disk.

```bash
# Verify-only:
./scripts/backup/restore-resumes.sh --backup-dir ~/Backups/placetrack --age-identity ~/.config/placetrack/backup-identity.key
./scripts/backup/restore-offer-letters.sh --backup-dir ~/Backups/placetrack --age-identity ~/.config/placetrack/backup-identity.key

# Isolated restore into a new volume (--apply + --confirm-restore required):
./scripts/backup/restore-resumes.sh \
  --backup-dir ~/Backups/placetrack \
  --age-identity ~/.config/placetrack/backup-identity.key \
  --target-volume placement_management_system_hcl_resume_storage_restored_20261226 \
  --apply \
  --confirm-restore placement_management_system_hcl_resume_storage_restored_20261226
```

- **Ownership:** During `--apply`, the scripts dynamically query `id -u` / `id -g` from the local `placement_management_system_hcl-backend` image (`placetrack` user) using `--pull=never --network none` (or accept `--owner-uid-gid`) and apply `chown -R` with `750`/`640` permissions.
- **Failure investigation:** If extraction or ownership fails after creating the new target volume, the volume is preserved for inspection and never auto-deleted.
- **Next step:** Database-to-file storage-key consistency checking and coordinated full restoration (`restore-all.sh`) remain Phase 8B.7c.

---

# PlaceTrack Coordinated Full-System Restore (Phase 8B.7c)

## Overview (`restore-all.sh`)

`scripts/backup/restore-all.sh` selects a **single UTC-matched backup set** (`mysql`, `resume_volume`, `offer_letter_volume` sharing the exact same `YYYYMMDDTHHMMSSZ` timestamp), acquires `.placetrack-backup.lock`, verifies all three backups, restores into three **new isolated targets**, and runs read-only database-to-file consistency checks (`resumes.storage_key` and `offers.offer_letter_storage_key` vs. restored volume files).

```bash
# Verify-only (default):
./scripts/backup/restore-all.sh \
  --backup-dir ~/Backups/placetrack \
  --age-identity ~/.config/placetrack/backup-identity.key

# Coordinated isolated restore (--apply + all 3 confirmations required):
./scripts/backup/restore-all.sh \
  --backup-dir ~/Backups/placetrack \
  --env-file ~/.config/placetrack/docker-test.env \
  --age-identity ~/.config/placetrack/backup-identity.key \
  --set-timestamp 20261226T020000Z \
  --target-db placetrack_restore_test_20261226T020000Z \
  --target-resume-volume placement_management_system_hcl_resume_storage_restored_20261226T020000Z \
  --target-offer-volume placement_management_system_hcl_offer_letter_storage_restored_20261226T020000Z \
  --apply \
  --confirm-db placetrack_restore_test_20261226T020000Z \
  --confirm-resume-volume placement_management_system_hcl_resume_storage_restored_20261226T020000Z \
  --confirm-offer-volume placement_management_system_hcl_offer_letter_storage_restored_20261226T020000Z \
  --report-file ~/Backups/placetrack/restore-report-20261226T020000Z.json
```

## Consistency & Failure Handling

- **Consistency checks:** Verifies zero missing files, zero orphaned volume files, zero symlinks, and zero path-traversal keys without modifying files or DB records.
- **Partial failures:** Restored scratch targets are always preserved for investigation and never auto-dropped; `--report-file` records per-stage status (`verify`, `mysql_restore`, `resume_restore`, `offer_restore`, `consistency_check`) and `overall_status`.
- **Current limitation:** `restore-all.sh` restores into isolated scratch targets and does not restart or switch the live `backend` container automatically; live drill execution remains Phase 8B.7d.
