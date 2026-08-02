#!/usr/bin/env bash
set -euo pipefail

CONFIG_FILE="${BLOG_CONFIG_FILE:-/etc/blog/blog.env}"
set -a
source "$CONFIG_FILE"
set +a
BACKUP_ROOT="${BLOG_BACKUP_ROOT:-/var/backups/cunyu-blog}"
DATABASE_NAME="${BLOG_DB_NAME:-blog}"
STAMP="$(date +%Y%m%d-%H%M%S)"
STAGING_DIR=""
PLAIN_ARCHIVE="$BACKUP_ROOT/blog-$STAMP.tar.gz"
ENCRYPTED_FILE="$PLAIN_ARCHIVE.enc"

cleanup() {
  if [[ -n "$STAGING_DIR" && -d "$STAGING_DIR" ]]; then
    find "$STAGING_DIR" -maxdepth 1 -type f -name '*.gz' -exec shred -u {} + 2>/dev/null || true
    rm -rf -- "$STAGING_DIR"
  fi
  if [[ -f "$PLAIN_ARCHIVE" ]]; then
    shred -u "$PLAIN_ARCHIVE"
  fi
}
trap cleanup EXIT

install -d -m 0700 "$BACKUP_ROOT"
if [[ -z "${BLOG_BACKUP_ENCRYPTION_KEY:-}" ]]; then
  echo "BLOG_BACKUP_ENCRYPTION_KEY is required" >&2
  exit 1
fi
if [[ -z "${BLOG_UPLOAD_ROOT:-}" || "$BLOG_UPLOAD_ROOT" == "/" ]]; then
  echo "BLOG_UPLOAD_ROOT must be an explicit directory" >&2
  exit 1
fi

STAGING_DIR="$(mktemp -d "$BACKUP_ROOT/.backup-$STAMP.XXXXXX")"
install -d -m 0700 "$STAGING_DIR/uploads"

MYSQL_PWD="$BLOG_DB_PASSWORD" mysqldump \
  --single-transaction --routines --triggers --no-tablespaces \
  -h 127.0.0.1 -u "$BLOG_DB_USERNAME" "$DATABASE_NAME" | gzip -9 > "$STAGING_DIR/database.sql.gz"

if [[ -d "$BLOG_UPLOAD_ROOT" ]]; then
  cp -a "$BLOG_UPLOAD_ROOT/." "$STAGING_DIR/uploads/"
fi

{
  echo "format=2"
  echo "created_at=$(date --iso-8601=seconds)"
  echo "database=$DATABASE_NAME"
} > "$STAGING_DIR/metadata"

(
  cd "$STAGING_DIR"
  sha256sum database.sql.gz > checksums.sha256
  find uploads -type f -print0 | sort -z | xargs -0 -r sha256sum >> checksums.sha256
  tar -czf "$PLAIN_ARCHIVE" database.sql.gz metadata checksums.sha256 uploads
)

openssl enc -aes-256-cbc -salt -pbkdf2 \
  -pass env:BLOG_BACKUP_ENCRYPTION_KEY \
  -in "$PLAIN_ARCHIVE" -out "$ENCRYPTED_FILE"

openssl enc -d -aes-256-cbc -pbkdf2 \
  -pass env:BLOG_BACKUP_ENCRYPTION_KEY \
  -in "$ENCRYPTED_FILE" | tar -tzf - >/dev/null

chmod 0600 "$ENCRYPTED_FILE"
find "$BACKUP_ROOT" -type f -name '*.enc' -mtime +14 -delete

echo "Encrypted database and upload backup created: $ENCRYPTED_FILE"
