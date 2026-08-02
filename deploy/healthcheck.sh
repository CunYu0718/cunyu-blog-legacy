#!/usr/bin/env bash
set -euo pipefail

STATE_DIR="${BLOG_MONITOR_STATE_DIR:-/var/lib/blog-monitor}"
STATE_FILE="$STATE_DIR/health.state"
PUBLIC_URL="${BLOG_PUBLIC_HEALTH_URL:-https://cunyu.xyz/}"
WEBHOOK="${BLOG_ALERT_WEBHOOK:-}"

mkdir -p "$STATE_DIR"

backend_ok=false
frontend_ok=false
discovery_ok=false
if curl --fail --silent --show-error --max-time 8 http://127.0.0.1:8080/actuator/health | grep -q '"status":"UP"'; then
  backend_ok=true
fi
if curl --fail --silent --show-error --max-time 12 --output /dev/null "$PUBLIC_URL"; then
  frontend_ok=true
fi
if curl --fail --silent --show-error --max-time 8 --output /dev/null http://127.0.0.1:8080/api/posts/archives \
    && curl --fail --silent --show-error --max-time 8 --output /dev/null http://127.0.0.1:8080/sitemap.xml \
    && curl --fail --silent --show-error --max-time 8 --output /dev/null http://127.0.0.1:8080/rss.xml; then
  discovery_ok=true
fi

next_state=down
if [[ "$backend_ok" == true && "$frontend_ok" == true && "$discovery_ok" == true ]]; then
  next_state=up
fi
previous_state="$(test -f "$STATE_FILE" && sed -n '1p' "$STATE_FILE" || true)"

notify() {
  local message="$1"
  if [[ -n "$WEBHOOK" ]]; then
    curl --fail --silent --show-error --max-time 10 \
      -H 'Content-Type: application/json' \
      --data "{\"text\":\"$message\"}" \
      "$WEBHOOK" >/dev/null || true
  fi
}

if [[ "$next_state" != "$previous_state" ]]; then
  if [[ "$next_state" == up ]]; then
    notify "村雨计算机学习手记健康检查已恢复：后端、公开页面与内容发现接口均正常。"
  else
    notify "村雨计算机学习手记健康检查失败：backend=$backend_ok frontend=$frontend_ok discovery=$discovery_ok"
  fi
fi
printf '%s\n' "$next_state" > "$STATE_FILE"

if [[ "$next_state" != up ]]; then
  echo "Health check failed: backend=$backend_ok frontend=$frontend_ok discovery=$discovery_ok" >&2
  exit 1
fi
