#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="/data/blog"
TEST_ROOT="$(mktemp -d /tmp/blog-restore-test.XXXXXX)"
TEST_UPLOAD_ROOT="$TEST_ROOT/uploads"
TEST_BACKUP_ROOT="$TEST_ROOT/backups"
TEST_LOG="$TEST_ROOT/service.log"
TEST_MYSQL_CALLS="$TEST_ROOT/mysql-calls"
TEST_CONFIG="$TEST_ROOT/blog.env"

cleanup() {
  rm -rf -- "$TEST_ROOT"
}
trap cleanup EXIT

systemctl() {
  case "$1" in
    is-active) return 0 ;;
    stop|start) echo "$1 $2" >> "$TEST_LOG" ;;
    *) return 1 ;;
  esac
}

mysqldump() {
  echo 'DROP TABLE IF EXISTS restore_fixture;'
  echo 'CREATE TABLE restore_fixture (id BIGINT PRIMARY KEY);'
  echo 'INSERT INTO restore_fixture VALUES (1);'
}

mysql() {
  local call_number=1
  if [[ -f "$TEST_MYSQL_CALLS" ]]; then
    call_number="$(( $(cat "$TEST_MYSQL_CALLS") + 1 ))"
  fi
  echo "$call_number" > "$TEST_MYSQL_CALLS"
  if [[ -f "$TEST_ROOT/fail-next-import" ]]; then
    rm -f "$TEST_ROOT/fail-next-import"
    cat > "$TEST_ROOT/mysql-import-$call_number.sql"
    return 1
  fi
  cat > "$TEST_ROOT/mysql-import-$call_number.sql"
}

export -f systemctl mysqldump mysql
export TEST_LOG TEST_MYSQL_CALLS TEST_ROOT

mkdir -p "$TEST_UPLOAD_ROOT" "$TEST_BACKUP_ROOT"
echo 'backup upload' > "$TEST_UPLOAD_ROOT/backup.txt"
{
  echo 'BLOG_DB_NAME=blog'
  echo 'BLOG_DB_USERNAME=blog_user'
  echo 'BLOG_DB_PASSWORD=test-password'
  echo 'BLOG_BACKUP_ENCRYPTION_KEY=test-restore-encryption-key'
  echo "BLOG_BACKUP_ROOT=$TEST_BACKUP_ROOT"
  echo "BLOG_UPLOAD_ROOT=$TEST_UPLOAD_ROOT"
  echo 'BLOG_RUNTIME_USER='
  echo 'BLOG_RUNTIME_GROUP='
} > "$TEST_CONFIG"

env BLOG_CONFIG_FILE="$TEST_CONFIG" "$PROJECT_ROOT/deploy/backup.sh" >/dev/null
BACKUP_FILE="$(find "$TEST_BACKUP_ROOT" -maxdepth 1 -type f -name '*.enc' -print -quit)"
[[ -n "$BACKUP_FILE" ]]

rm -f "$TEST_UPLOAD_ROOT/backup.txt"
echo 'current upload' > "$TEST_UPLOAD_ROOT/current.txt"
env BLOG_CONFIG_FILE="$TEST_CONFIG" CONFIRM_RESTORE=yes \
  "$PROJECT_ROOT/deploy/restore-backup.sh" "$BACKUP_FILE" >/dev/null

[[ -f "$TEST_UPLOAD_ROOT/backup.txt" ]]
[[ ! -f "$TEST_UPLOAD_ROOT/current.txt" ]]
PREVIOUS_UPLOAD_ROOT="$(find "$TEST_ROOT" -maxdepth 1 -type d -name 'uploads.pre-restore-*' -print -quit)"
[[ -n "$PREVIOUS_UPLOAD_ROOT" && -f "$PREVIOUS_UPLOAD_ROOT/current.txt" ]]
grep -qx 'stop blog-backend.service' "$TEST_LOG"
grep -qx 'start blog-backend.service' "$TEST_LOG"
grep -q 'CREATE TABLE restore_fixture' "$TEST_ROOT/mysql-import-1.sql"

rm -f "$TEST_UPLOAD_ROOT/backup.txt"
echo 'rollback upload' > "$TEST_UPLOAD_ROOT/rollback.txt"
touch "$TEST_ROOT/fail-next-import"
if env BLOG_CONFIG_FILE="$TEST_CONFIG" CONFIRM_RESTORE=yes \
  "$PROJECT_ROOT/deploy/restore-backup.sh" "$BACKUP_FILE" >/dev/null 2>&1; then
  echo 'Restore failure fixture unexpectedly succeeded' >&2
  exit 1
fi
[[ -f "$TEST_UPLOAD_ROOT/rollback.txt" ]]
[[ ! -f "$TEST_UPLOAD_ROOT/backup.txt" ]]
grep -q 'CREATE TABLE restore_fixture' "$TEST_ROOT/mysql-import-3.sql"
[[ "$(grep -c '^stop blog-backend.service$' "$TEST_LOG")" == "2" ]]
[[ "$(grep -c '^start blog-backend.service$' "$TEST_LOG")" == "2" ]]

echo 'Restore backup checks passed'
