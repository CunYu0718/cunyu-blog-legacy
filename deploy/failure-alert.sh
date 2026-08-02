#!/usr/bin/env bash
set -euo pipefail

FAILED_UNIT="${1:-unknown-unit}"
WEBHOOK="${BLOG_ALERT_WEBHOOK:-}"

echo "Blog unit failed: $FAILED_UNIT" >&2
if [[ -n "$WEBHOOK" ]]; then
  curl --fail --silent --show-error --max-time 10 \
    -H 'Content-Type: application/json' \
    --data "{\"text\":\"村雨计算机学习手记任务失败：$FAILED_UNIT，请检查 systemd 日志。\"}" \
    "$WEBHOOK" >/dev/null || true
fi
