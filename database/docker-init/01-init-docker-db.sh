#!/bin/sh
set -eu

SCHEMA_FILE="/opt/placetrack/schema.sql"
TARGET_DB="${MYSQL_DATABASE:-}"

if [ -z "$TARGET_DB" ]; then
    echo "ERROR: MYSQL_DATABASE must be set and non-empty." >&2
    exit 1
fi

if ! printf '%s' "$TARGET_DB" | grep -Eq '^[a-zA-Z_][a-zA-Z0-9_]{0,63}$'; then
    echo "ERROR: Invalid MYSQL_DATABASE identifier." >&2
    exit 1
fi

if [ ! -r "$SCHEMA_FILE" ]; then
    echo "ERROR: Schema file not found or unreadable at $SCHEMA_FILE." >&2
    exit 1
fi

CREATE_COUNT="$(grep -Fc 'CREATE DATABASE IF NOT EXISTS placement_management' "$SCHEMA_FILE" || true)"
USE_COUNT="$(grep -Fxc 'USE placement_management;' "$SCHEMA_FILE" || true)"

if [ "$CREATE_COUNT" -ne 1 ] || [ "$USE_COUNT" -ne 1 ]; then
    echo "ERROR: Expected exactly one CREATE DATABASE and one USE statement in $SCHEMA_FILE (found create=$CREATE_COUNT, use=$USE_COUNT)." >&2
    exit 1
fi

echo "Initializing isolated Docker MySQL database '$TARGET_DB' from $SCHEMA_FILE..."

sed \
    -e "s/^CREATE DATABASE IF NOT EXISTS placement_management$/CREATE DATABASE IF NOT EXISTS \`$TARGET_DB\`/" \
    -e "s/^USE placement_management;$/USE \`$TARGET_DB\`;/" \
    "$SCHEMA_FILE" | MYSQL_PWD="${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD is required}" mysql --protocol=socket -uroot

echo "Isolated Docker MySQL database '$TARGET_DB' initialized successfully."
