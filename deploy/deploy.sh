#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="/data/blog"
RELEASE_ROOT="$PROJECT_ROOT/releases"
CURRENT_LINK="$PROJECT_ROOT/current"
RELEASE_ID="$(date +%Y%m%d-%H%M%S)"
RELEASE_DIR="$RELEASE_ROOT/$RELEASE_ID"
SOURCE_JAR="$PROJECT_ROOT/backend/target/blog-0.0.1-SNAPSHOT.jar"
PREVIOUS_RELEASE=""
SWITCHED=false

if [[ "$EUID" -ne 0 ]]; then
  echo "Run this deployment as root." >&2
  exit 1
fi
if [[ ! -f /etc/blog/blog.env ]]; then
  echo "/etc/blog/blog.env is missing." >&2
  exit 1
fi
if [[ ! -f /etc/letsencrypt/live/cunyu.xyz/fullchain.pem ]]; then
  echo "TLS certificate is missing; issue it before deployment." >&2
  exit 1
fi

ensure_runtime_account() {
  if ! getent group blog >/dev/null; then
    groupadd --system blog
  fi
  if ! id -u blog >/dev/null 2>&1; then
    useradd --system --gid blog --home-dir /nonexistent --shell /usr/sbin/nologin blog
  fi
  chown root:blog "$PROJECT_ROOT/backend" "$PROJECT_ROOT/backend/target"
  chmod 0750 "$PROJECT_ROOT/backend" "$PROJECT_ROOT/backend/target"
  install -d -o blog -g blog -m 0750 "$PROJECT_ROOT/backend/uploads"
}

prepare_release() {
  local target="$1"
  chmod 0755 "$target"
  find "$target/frontend" -type d -exec chmod 0755 {} +
  find "$target/frontend" -type f -exec chmod 0644 {} +
  chown -R root:blog "$target/backend"
  find "$target/backend" -type d -exec chmod 0750 {} +
  find "$target/backend" -type f -exec chmod 0640 {} +
}

switch_release() {
  local target="$1"
  local pending_link="$PROJECT_ROOT/.current-$RELEASE_ID"
  ln -s "$target" "$pending_link"
  mv -Tf "$pending_link" "$CURRENT_LINK"
}

wait_for_backend() {
  for attempt in {1..30}; do
    if curl --fail --silent --max-time 2 http://127.0.0.1:8080/actuator/health >/dev/null; then
      return 0
    fi
    sleep 1
  done
  echo "Backend health check failed." >&2
  return 1
}

wait_for_public_site() {
  for attempt in {1..20}; do
    if curl --fail --silent --max-time 4 https://cunyu.xyz/ >/dev/null \
        && curl --fail --silent --max-time 4 https://cunyu.xyz/archives >/dev/null \
        && curl --fail --silent --max-time 4 https://cunyu.xyz/sitemap.xml >/dev/null \
        && [[ "$(curl --silent --show-error --max-time 4 --output /dev/null --write-out '%{http_code}' https://cunyu.xyz/deployment-route-check)" == "404" ]] \
        && curl --silent --show-error --max-time 4 https://cunyu.xyz/deployment-route-check | grep -q '<html lang="zh-CN"'; then
      return 0
    fi
    sleep 1
  done
  echo "Public site smoke check failed." >&2
  return 1
}

rollback() {
  if [[ "$SWITCHED" == true && -n "$PREVIOUS_RELEASE" && -d "$PREVIOUS_RELEASE" ]]; then
    switch_release "$PREVIOUS_RELEASE"
    systemctl restart blog-backend || true
    systemctl reload nginx || true
  fi
}
trap rollback ERR

install -d -m 0755 "$RELEASE_ROOT" /var/www/letsencrypt /etc/blog
ensure_runtime_account

# Convert older in-place installations once, before any build can overwrite their running JAR.
if [[ ! -L "$CURRENT_LINK" ]]; then
  BOOTSTRAP_RELEASE="$RELEASE_ROOT/bootstrap-$RELEASE_ID"
  install -d -m 0755 "$BOOTSTRAP_RELEASE/frontend" "$BOOTSTRAP_RELEASE/backend"
  cp -a "$PROJECT_ROOT/frontend/dist/." "$BOOTSTRAP_RELEASE/frontend/"
  cp -a "$SOURCE_JAR" "$BOOTSTRAP_RELEASE/backend/blog.jar"
  prepare_release "$BOOTSTRAP_RELEASE"
  switch_release "$BOOTSTRAP_RELEASE"
fi
PREVIOUS_RELEASE="$(readlink -f "$CURRENT_LINK")"

install -m 0644 "$PROJECT_ROOT/deploy/nginx-default.conf" /etc/nginx/sites-available/default
install -m 0644 "$PROJECT_ROOT/deploy/nginx-cunyu.xyz.conf" /etc/nginx/sites-available/cunyu.xyz
install -m 0644 "$PROJECT_ROOT/deploy/blog-backend.service" /etc/systemd/system/blog-backend.service
install -m 0644 "$PROJECT_ROOT/deploy/blog-backup.service" /etc/systemd/system/blog-backup.service
install -m 0644 "$PROJECT_ROOT/deploy/blog-backup.timer" /etc/systemd/system/blog-backup.timer
install -m 0644 "$PROJECT_ROOT/deploy/blog-healthcheck.service" /etc/systemd/system/blog-healthcheck.service
install -m 0644 "$PROJECT_ROOT/deploy/blog-healthcheck.timer" /etc/systemd/system/blog-healthcheck.timer
install -m 0644 "$PROJECT_ROOT/deploy/blog-failure-alert@.service" /etc/systemd/system/blog-failure-alert@.service
chmod 0755 "$PROJECT_ROOT/deploy/healthcheck.sh" "$PROJECT_ROOT/deploy/failure-alert.sh"
nginx -t
systemctl daemon-reload

# The first immutable deployment moves the running service away from backend/target.
if [[ "$PREVIOUS_RELEASE" == *"/bootstrap-"* ]]; then
  systemctl restart blog-backend
  wait_for_backend
fi

install -d -m 0755 "$RELEASE_DIR/frontend" "$RELEASE_DIR/backend"
cd "$PROJECT_ROOT/frontend"
npm run build -- --outDir "$RELEASE_DIR/frontend" --emptyOutDir

cd "$PROJECT_ROOT/backend"
mvn package
install -m 0640 -o root -g blog "$SOURCE_JAR" "$RELEASE_DIR/backend/blog.jar"
prepare_release "$RELEASE_DIR"

switch_release "$RELEASE_DIR"
SWITCHED=true
systemctl restart blog-backend
wait_for_backend
systemctl reload nginx
wait_for_public_site
systemctl enable --now blog-backup.timer
systemctl enable --now blog-healthcheck.timer
systemctl is-active --quiet blog-backend
systemctl is-active --quiet nginx
SWITCHED=false
trap - ERR

ACTIVE_RELEASE="$(readlink -f "$CURRENT_LINK")"
while IFS= read -r expired_release; do
  if [[ "$expired_release" != "$ACTIVE_RELEASE" ]]; then
    rm -rf -- "$expired_release"
  fi
done < <(find "$RELEASE_ROOT" -mindepth 1 -maxdepth 1 -type d -mtime +30 -print)

echo "Published release $RELEASE_ID"
