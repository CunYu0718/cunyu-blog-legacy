#!/usr/bin/env bash
set -euo pipefail

if [[ "${CONFIRM_RESTORE:-}" != "yes" || $# -ne 1 ]]; then
  echo "Usage: CONFIRM_RESTORE=yes restore-backup.sh /absolute/path/to/backup.enc" >&2
  exit 2
fi

CONFIG_FILE="${BLOG_CONFIG_FILE:-/etc/blog/blog.env}"
set -a
source "$CONFIG_FILE"
set +a
BACKUP_FILE="$1"
DATABASE_NAME="${BLOG_DB_NAME:-blog}"
RUNTIME_USER="${BLOG_RUNTIME_USER-blog}"
RUNTIME_GROUP="${BLOG_RUNTIME_GROUP-blog}"
BACKEND_SERVICE="${BLOG_BACKEND_SERVICE:-blog-backend.service}"
RESTORE_DIR=""
PLAIN_ARCHIVE=""
DATABASE_BACKUP=""
DATABASE_RESTORE_STARTED=false
SERVICE_WAS_ACTIVE=false
STAGED_UPLOAD_ROOT=""
PREVIOUS_UPLOAD_ROOT=""
UPLOAD_SWAP_STARTED=false
HAD_UPLOAD_ROOT=false

restore_database_snapshot() {
  if [[ -n "$DATABASE_BACKUP" && -f "$DATABASE_BACKUP" ]]; then
    echo "Restore failed; rolling the database back to its pre-restore snapshot" >&2
    gzip -dc "$DATABASE_BACKUP" \
      | MYSQL_PWD="$BLOG_DB_PASSWORD" mysql -h 127.0.0.1 -u "$BLOG_DB_USERNAME" "$DATABASE_NAME"
  fi
}

restore_previous_uploads() {
  if [[ "$UPLOAD_SWAP_STARTED" != true ]]; then
    return
  fi
  if [[ -e "$BLOG_UPLOAD_ROOT" ]]; then
    FAILED_UPLOAD_ROOT="$UPLOAD_PARENT/$UPLOAD_NAME.failed-restore-$(date +%Y%m%d-%H%M%S)"
    mv -- "$BLOG_UPLOAD_ROOT" "$FAILED_UPLOAD_ROOT"
    echo "Failed restored uploads retained at $FAILED_UPLOAD_ROOT" >&2
  fi
  if [[ "$HAD_UPLOAD_ROOT" == true && -n "$PREVIOUS_UPLOAD_ROOT" && -e "$PREVIOUS_UPLOAD_ROOT" ]]; then
    mv -- "$PREVIOUS_UPLOAD_ROOT" "$BLOG_UPLOAD_ROOT"
  fi
}

cleanup() {
  local exit_status="$?"
  set +e
  if [[ "$exit_status" -ne 0 && "$DATABASE_RESTORE_STARTED" == true ]]; then
    restore_database_snapshot
    restore_previous_uploads
  fi
  if [[ -n "$STAGED_UPLOAD_ROOT" && -d "$STAGED_UPLOAD_ROOT" ]]; then
    rm -rf -- "$STAGED_UPLOAD_ROOT"
  fi
  if [[ "$SERVICE_WAS_ACTIVE" == true ]]; then
    systemctl start "$BACKEND_SERVICE" || echo "Failed to restart $BACKEND_SERVICE" >&2
  fi
  if [[ -n "$PLAIN_ARCHIVE" && -f "$PLAIN_ARCHIVE" ]]; then
    shred -u "$PLAIN_ARCHIVE"
  fi
  if [[ -n "$DATABASE_BACKUP" && -f "$DATABASE_BACKUP" ]]; then
    shred -u "$DATABASE_BACKUP"
  fi
  if [[ -n "$RESTORE_DIR" && -d "$RESTORE_DIR" ]]; then
    rm -rf -- "$RESTORE_DIR"
  fi
}
trap cleanup EXIT

if [[ "$EUID" -ne 0 ]]; then
  echo "Restore must run as root so the backend can be stopped safely" >&2
  exit 2
fi
if [[ "$BACKUP_FILE" != /* || ! -f "$BACKUP_FILE" ]]; then
  echo "Backup file must be an existing absolute path" >&2
  exit 2
fi
if [[ -z "${BLOG_BACKUP_ENCRYPTION_KEY:-}" ]]; then
  echo "BLOG_BACKUP_ENCRYPTION_KEY is required" >&2
  exit 2
fi

RESTORE_DIR="$(mktemp -d /tmp/blog-restore.XXXXXX)"
DATABASE_SOURCE="$RESTORE_DIR/database.sql.gz"
MODERN_BACKUP=true

if [[ "$BACKUP_FILE" == *.sql.gz.enc ]]; then
  MODERN_BACKUP=false
  openssl enc -d -aes-256-cbc -pbkdf2 \
    -pass env:BLOG_BACKUP_ENCRYPTION_KEY \
    -in "$BACKUP_FILE" -out "$DATABASE_SOURCE"
  gzip -t "$DATABASE_SOURCE"
else
  PLAIN_ARCHIVE="$RESTORE_DIR/backup.tar.gz"
  openssl enc -d -aes-256-cbc -pbkdf2 \
    -pass env:BLOG_BACKUP_ENCRYPTION_KEY \
    -in "$BACKUP_FILE" -out "$PLAIN_ARCHIVE"

  while IFS= read -r entry; do
    if [[ "$entry" == /* || "$entry" == *"../"* || "$entry" == ".." ]]; then
      echo "Backup contains an unsafe path" >&2
      exit 2
    fi
  done < <(tar -tzf "$PLAIN_ARCHIVE")

  tar -xzf "$PLAIN_ARCHIVE" --no-same-owner --no-same-permissions -C "$RESTORE_DIR"
  if [[ ! -f "$DATABASE_SOURCE" || ! -f "$RESTORE_DIR/metadata" \
      || ! -f "$RESTORE_DIR/checksums.sha256" || ! -d "$RESTORE_DIR/uploads" ]]; then
    echo "Backup is incomplete" >&2
    exit 2
  fi
  if ! grep -qx 'format=2' "$RESTORE_DIR/metadata"; then
    echo "Backup format is not supported" >&2
    exit 2
  fi
  BACKUP_DATABASE="$(sed -n 's/^database=//p' "$RESTORE_DIR/metadata" | head -n 1)"
  if [[ "$BACKUP_DATABASE" != "$DATABASE_NAME" ]]; then
    echo "Backup database '$BACKUP_DATABASE' does not match target '$DATABASE_NAME'" >&2
    exit 2
  fi
  (
    cd "$RESTORE_DIR"
    sha256sum -c checksums.sha256
  )

  if [[ -z "${BLOG_UPLOAD_ROOT:-}" || "$BLOG_UPLOAD_ROOT" != /* || "$BLOG_UPLOAD_ROOT" == "/" ]]; then
    echo "BLOG_UPLOAD_ROOT must be an explicit absolute directory" >&2
    exit 2
  fi
  UPLOAD_PARENT="$(dirname "$BLOG_UPLOAD_ROOT")"
  UPLOAD_NAME="$(basename "$BLOG_UPLOAD_ROOT")"
  install -d -m 0750 "$UPLOAD_PARENT"
  STAGED_UPLOAD_ROOT="$(mktemp -d "$UPLOAD_PARENT/.${UPLOAD_NAME}.restore.XXXXXX")"
  chmod 0750 "$STAGED_UPLOAD_ROOT"
  cp -a "$RESTORE_DIR/uploads/." "$STAGED_UPLOAD_ROOT/"
  if [[ -n "$RUNTIME_USER" && -n "$RUNTIME_GROUP" ]]; then
    chown -R "$RUNTIME_USER:$RUNTIME_GROUP" "$STAGED_UPLOAD_ROOT"
  fi
fi

if systemctl is-active --quiet "$BACKEND_SERVICE"; then
  SERVICE_WAS_ACTIVE=true
  systemctl stop "$BACKEND_SERVICE"
fi

DATABASE_BACKUP="$RESTORE_DIR/pre-restore-database.sql.gz"
MYSQL_PWD="$BLOG_DB_PASSWORD" mysqldump \
  --single-transaction --routines --triggers --no-tablespaces \
  -h 127.0.0.1 -u "$BLOG_DB_USERNAME" "$DATABASE_NAME" | gzip -9 > "$DATABASE_BACKUP"
gzip -t "$DATABASE_BACKUP"

DATABASE_RESTORE_STARTED=true
gzip -dc "$DATABASE_SOURCE" \
  | MYSQL_PWD="$BLOG_DB_PASSWORD" mysql -h 127.0.0.1 -u "$BLOG_DB_USERNAME" "$DATABASE_NAME"

if [[ "$MODERN_BACKUP" == true ]]; then
  PREVIOUS_UPLOAD_ROOT="$UPLOAD_PARENT/$UPLOAD_NAME.pre-restore-$(date +%Y%m%d-%H%M%S)"
  UPLOAD_SWAP_STARTED=true
  if [[ -e "$BLOG_UPLOAD_ROOT" ]]; then
    HAD_UPLOAD_ROOT=true
    mv -- "$BLOG_UPLOAD_ROOT" "$PREVIOUS_UPLOAD_ROOT"
  fi
  mv -- "$STAGED_UPLOAD_ROOT" "$BLOG_UPLOAD_ROOT"
  STAGED_UPLOAD_ROOT=""
fi

if [[ "$SERVICE_WAS_ACTIVE" == true ]]; then
  systemctl start "$BACKEND_SERVICE"
  SERVICE_WAS_ACTIVE=false
fi
DATABASE_RESTORE_STARTED=false

if [[ "$MODERN_BACKUP" == true ]]; then
  echo "Database and uploads restored"
  if [[ "$HAD_UPLOAD_ROOT" == true ]]; then
    echo "Previous uploads retained at $PREVIOUS_UPLOAD_ROOT"
  fi
else
  echo "Legacy database-only backup restored"
fi
