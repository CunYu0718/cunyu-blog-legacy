#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="/data/blog"
TEST_DATABASE="blog_codex_migration_check"
APP_LOG="/tmp/blog-codex-integration.log"
ARTICLE_HTML="/tmp/blog-codex-article.html"
MEMBER_COOKIE="/tmp/blog-codex-member-cookie.txt"
MEMBER_RESPONSE="/tmp/blog-codex-member-response.json"
ADMIN_POST_RESPONSE="/tmp/blog-codex-admin-post-response.json"
ADMIN_POST_REQUEST="/tmp/blog-codex-admin-post-request.json"
APP_PID=""
TEST_UPLOAD_ROOT=""
CHECK_PHASE="startup"
FRONTEND_INDEX="$PROJECT_ROOT/frontend/dist/index.html"
SOCIAL_IMAGE="$PROJECT_ROOT/frontend/dist/og.jpg"
FAVICON="$PROJECT_ROOT/frontend/dist/favicon.png"
APPLE_TOUCH_ICON="$PROJECT_ROOT/frontend/dist/apple-touch-icon.png"
WEB_MANIFEST="$PROJECT_ROOT/frontend/dist/site.webmanifest"

cleanup() {
  EXIT_STATUS="$?"
  if [[ -n "$APP_PID" ]]; then
    kill "$APP_PID" 2>/dev/null || true
    wait "$APP_PID" 2>/dev/null || true
  fi
  if [[ -n "$TEST_UPLOAD_ROOT" && "$TEST_UPLOAD_ROOT" == /tmp/blog-codex-uploads.* ]]; then
    rm -rf -- "$TEST_UPLOAD_ROOT"
  fi
  mysql -uroot -e "DROP DATABASE IF EXISTS $TEST_DATABASE" >/dev/null
  rm -f "$ARTICLE_HTML" "$MEMBER_COOKIE" "$MEMBER_RESPONSE" "$ADMIN_POST_RESPONSE" "$ADMIN_POST_REQUEST"
  if [[ "$EXIT_STATUS" -ne 0 ]]; then
    echo "Integration check failed during: $CHECK_PHASE" >&2
    tail -n 80 "$APP_LOG" >&2 || true
  fi
}
trap cleanup EXIT

CHECK_PHASE="frontend social preview asset"
[[ -f "$SOCIAL_IMAGE" ]]
[[ "$(stat -c '%s' "$SOCIAL_IMAGE")" -le 300000 ]]
grep -q '/og.jpg' "$FRONTEND_INDEX"
[[ -f "$FAVICON" ]]
[[ "$(stat -c '%s' "$FAVICON")" -le 20000 ]]
grep -q '/favicon.png' "$FRONTEND_INDEX"
[[ -f "$APPLE_TOUCH_ICON" ]]
[[ "$(stat -c '%s' "$APPLE_TOUCH_ICON")" -le 50000 ]]
[[ -f "$WEB_MANIFEST" ]]
jq -e '.name == "村雨博客" and (.icons | length) == 2' "$WEB_MANIFEST" >/dev/null
grep -q '/site.webmanifest' "$FRONTEND_INDEX"

CHECK_PHASE="transactional backup restore"
"$PROJECT_ROOT/deploy/restore-backup-test.sh" >/dev/null

CHECK_PHASE="isolated upload fixtures"
TEST_UPLOAD_ROOT="$(mktemp -d /tmp/blog-codex-uploads.XXXXXX)"
cp -a "$PROJECT_ROOT/backend/uploads/." "$TEST_UPLOAD_ROOT/"
UPLOAD_REFERENCE_FIXTURE="33333333-3333-3333-3333-333333333333.png"
UPLOAD_ORPHAN_FIXTURE="44444444-4444-4444-4444-444444444444.png"
mkdir -p "$TEST_UPLOAD_ROOT/images"
cp "$FAVICON" "$TEST_UPLOAD_ROOT/images/$UPLOAD_REFERENCE_FIXTURE"
cp "$FAVICON" "$TEST_UPLOAD_ROOT/images/$UPLOAD_ORPHAN_FIXTURE"
touch -d '2 days ago' "$TEST_UPLOAD_ROOT/images/$UPLOAD_REFERENCE_FIXTURE"
touch -d '2 days ago' "$TEST_UPLOAD_ROOT/images/$UPLOAD_ORPHAN_FIXTURE"

DB_PASSWORD="$(sed -n 's/^Environment=BLOG_DB_PASSWORD=//p' /etc/systemd/system/blog-backend.service | head -n 1)"
if [[ -z "$DB_PASSWORD" ]]; then
  DB_PASSWORD="$(sed -n 's/^BLOG_DB_PASSWORD=//p' /etc/blog/blog.env | head -n 1)"
fi

mysql -uroot -e "DROP DATABASE IF EXISTS $TEST_DATABASE; CREATE DATABASE $TEST_DATABASE CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; GRANT ALL PRIVILEGES ON $TEST_DATABASE.* TO 'blog_user'@'localhost';"
mysqldump -uroot --single-transaction blog | mysql -uroot "$TEST_DATABASE"
STARTUP_REPAIR_POST_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "
  INSERT INTO posts (
    slug, title, summary, content, author, category, tags, cover_image_url,
    featured, reading_minutes, view_count, status, published_at, scheduled_at, created_at, updated_at
  ) VALUES (
    NULL, 'Integration startup repair', 'Startup repair fixture',
    'Referenced image /api/uploads/images/$UPLOAD_REFERENCE_FIXTURE', 'Integration', '', '', '',
    NULL, 1, 0, 'PUBLISHED', NULL, NULL, '2000-01-01 00:00:00', '2000-01-01 00:00:00'
  );
  SELECT LAST_INSERT_ID();
")"
mysql -uroot "$TEST_DATABASE" -e "
  SET @stable_time = '2001-01-01 00:00:00';
  INSERT INTO posts (
    slug, title, summary, content, author, category, tags, cover_image_url,
    featured, reading_minutes, view_count, status, published_at, scheduled_at, created_at, updated_at
  ) VALUES
    ('integration-stable-post-a', 'IntegrationStablePaging A', 'Stable paging fixture',
     'IntegrationStablePaging content', 'Integration', 'IntegrationStablePaging', '',
     '/images/hero-anime-blue.jpg', 0, 1, 0, 'PUBLISHED', @stable_time, NULL, @stable_time, @stable_time),
    ('integration-stable-post-b', 'IntegrationStablePaging B', 'Stable paging fixture',
     'IntegrationStablePaging content', 'Integration', 'IntegrationStablePaging', '',
     '/images/hero-anime-blue.jpg', 0, 1, 0, 'PUBLISHED', @stable_time, NULL, @stable_time, @stable_time),
    ('integration-scheduled-post', 'Integration scheduled publication', 'Scheduled publication fixture',
     'Scheduled publication content', 'Integration', 'IntegrationScheduled', '',
     '/images/hero-anime-blue.jpg', 0, 1, 0, 'SCHEDULED', NULL, '2001-01-02 00:00:00',
     @stable_time, @stable_time);
"
STABLE_POST_A_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM posts WHERE slug = 'integration-stable-post-a';")"
STABLE_POST_B_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM posts WHERE slug = 'integration-stable-post-b';")"
SCHEDULED_POST_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM posts WHERE slug = 'integration-scheduled-post';")"

env \
  SERVER_PORT=18080 \
  BLOG_SERVER_ADDRESS=127.0.0.1 \
  BLOG_DB_URL="jdbc:mysql://127.0.0.1:3306/$TEST_DATABASE?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true" \
  BLOG_DB_USERNAME=blog_user \
  BLOG_DB_PASSWORD="$DB_PASSWORD" \
  BLOG_FRONTEND_INDEX="$FRONTEND_INDEX" \
  BLOG_SITE_URL=http://127.0.0.1:18080 \
  BLOG_CORS_ALLOWED_ORIGINS=http://127.0.0.1:15174 \
  BLOG_UPLOAD_ROOT="$TEST_UPLOAD_ROOT" \
  BLOG_UPLOADS_CLEANUP_CRON='*/1 * * * * *' \
  BLOG_ACCOUNT_EMAIL_ENABLED=false \
  BLOG_NEWSLETTER_ENABLED=false \
  BLOG_NOTIFICATIONS_ENABLED=false \
  java -jar "$PROJECT_ROOT/backend/target/blog-0.0.1-SNAPSHOT.jar" >"$APP_LOG" 2>&1 &
APP_PID="$!"

for attempt in {1..40}; do
  if curl --fail --silent --max-time 2 http://127.0.0.1:18080/actuator/health >/dev/null; then
    break
  fi
  if [[ "$attempt" == 40 ]]; then
    tail -n 120 "$APP_LOG" >&2
    exit 1
  fi
  sleep 1
done

CHECK_PHASE="targeted startup repair, scheduled publication and upload cleanup"
for attempt in {1..15}; do
  STARTUP_REPAIR_COUNT="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE id = $STARTUP_REPAIR_POST_ID AND slug IS NOT NULL AND TRIM(slug) <> '' AND category = '随笔' AND tags = '博客, 记录' AND cover_image_url = '/images/hero-anime-blue.jpg' AND featured = 1 AND published_at = created_at;")"
  STARTUP_REPAIR_TAGS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM post_tags WHERE post_id = $STARTUP_REPAIR_POST_ID;")"
  if [[ "$STARTUP_REPAIR_COUNT" == "1" && "$STARTUP_REPAIR_TAGS" == "2" ]]; then
    break
  fi
  if [[ "$attempt" == 15 ]]; then
    mysql -uroot "$TEST_DATABASE" -e "SELECT id, slug, category, tags, cover_image_url, featured, published_at, created_at FROM posts WHERE id = $STARTUP_REPAIR_POST_ID;" >&2
    mysql -uroot "$TEST_DATABASE" -e "SELECT relation.post_id, tag.name FROM post_tags relation JOIN tags tag ON tag.id = relation.tag_id WHERE relation.post_id = $STARTUP_REPAIR_POST_ID;" >&2
    exit 1
  fi
  sleep 1
done
for attempt in {1..15}; do
  SCHEDULED_PUBLICATION_COUNT="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE id = $SCHEDULED_POST_ID AND status = 'PUBLISHED' AND published_at = '2001-01-02 00:00:00' AND scheduled_at IS NULL;")"
  if [[ "$SCHEDULED_PUBLICATION_COUNT" == "1" ]]; then
    break
  fi
  if [[ "$attempt" == 15 ]]; then
    echo "Scheduled publication did not release the due post" >&2
    exit 1
  fi
  sleep 1
done
for attempt in {1..15}; do
  if [[ ! -f "$TEST_UPLOAD_ROOT/images/$UPLOAD_ORPHAN_FIXTURE" ]]; then
    break
  fi
  if [[ "$attempt" == 15 ]]; then
    echo "Scheduled upload cleanup did not remove the orphan fixture" >&2
    exit 1
  fi
  sleep 1
done
[[ -f "$TEST_UPLOAD_ROOT/images/$UPLOAD_REFERENCE_FIXTURE" ]]

curl --fail --silent http://127.0.0.1:18080/api/posts | jq -e '.content | type == "array"' >/dev/null
CHECK_PHASE="public query boundaries"
printf -v OVERSIZED_QUERY '%*s' 121 ''
OVERSIZED_QUERY="${OVERSIZED_QUERY// /a}"
[[ "$(curl --silent --output /dev/null --write-out '%{http_code}' --get \
  --data-urlencode "q=$OVERSIZED_QUERY" http://127.0.0.1:18080/api/posts)" == "400" ]]
[[ "$(curl --silent --output /dev/null --write-out '%{http_code}' \
  http://127.0.0.1:18080/api/posts/999999999999999999999)" == "404" ]]
curl --fail --silent http://127.0.0.1:18080/api/site/capabilities \
  | jq -e '.accountEmailEnabled == false and .newsletterEnabled == false and .commentNotificationsEnabled == false' >/dev/null
curl --fail --silent 'http://127.0.0.1:18080/api/posts/1/comments?page=0&size=500' \
  | jq -e '.size == 50 and (.content | length) <= 50 and all(.content[]; has("email") | not)' >/dev/null
curl --fail --silent 'http://127.0.0.1:18080/api/posts/1?track=true' >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COALESCE(SUM(views), 0) FROM post_daily_stats WHERE post_id = 1;")" -ge 1 ]]
CHECK_PHASE="stable public post pagination"
curl --fail --silent --get \
  --data-urlencode 'category=IntegrationStablePaging' \
  --data-urlencode 'page=0' \
  --data-urlencode 'size=2' \
  http://127.0.0.1:18080/api/posts \
  | jq -e --argjson first "$STABLE_POST_B_ID" --argjson second "$STABLE_POST_A_ID" \
    '.page == 0 and .size == 2 and .content[0].id == $first and .content[1].id == $second' >/dev/null
curl --fail --silent --get \
  --data-urlencode 'q=IntegrationStablePaging' \
  --data-urlencode 'category=IntegrationStablePaging' \
  --data-urlencode 'page=0' \
  --data-urlencode 'size=2' \
  http://127.0.0.1:18080/api/posts \
  | jq -e --argjson first "$STABLE_POST_B_ID" --argjson second "$STABLE_POST_A_ID" \
    '.page == 0 and .size == 2 and .content[0].id == $first and .content[1].id == $second' >/dev/null
CHECK_PHASE="public metadata projections"
PUBLIC_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE status = 'PUBLISHED' OR (status = 'SCHEDULED' AND scheduled_at <= NOW());")"
PUBLIC_CATEGORIES="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(DISTINCT NULLIF(TRIM(category), '')) FROM posts WHERE status = 'PUBLISHED' OR (status = 'SCHEDULED' AND scheduled_at <= NOW());")"
PUBLIC_TAGS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(DISTINCT relation.tag_id) FROM posts post JOIN post_tags relation ON relation.post_id = post.id WHERE post.status = 'PUBLISHED' OR (post.status = 'SCHEDULED' AND post.scheduled_at <= NOW());")"
PUBLIC_READS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COALESCE(SUM(view_count), 0) FROM posts WHERE status = 'PUBLISHED' OR (status = 'SCHEDULED' AND scheduled_at <= NOW());")"
[[ "$(curl --fail --silent http://127.0.0.1:18080/api/posts/categories | jq 'length')" == "$PUBLIC_CATEGORIES" ]]
[[ "$(curl --fail --silent http://127.0.0.1:18080/api/posts/tags | jq 'length')" == "$PUBLIC_TAGS" ]]
curl --fail --silent http://127.0.0.1:18080/api/posts/archives \
  | jq -e 'length > 0 and all(.[]; .year >= 2000 and .month >= 1 and .month <= 12 and .postCount > 0)' >/dev/null
curl --fail --silent 'http://127.0.0.1:18080/api/posts/archives/2001/1?page=0&size=50' \
  | jq -e '.content | any(.author == "Integration")' >/dev/null
curl --fail --silent 'http://127.0.0.1:18080/api/posts/authors/Integration?page=0&size=50' \
  | jq -e '.content | length >= 2 and all(.[]; .author == "Integration")' >/dev/null
curl --fail --silent http://127.0.0.1:18080/api/posts/stats \
  | jq -e --argjson posts "$PUBLIC_POSTS" --argjson categories "$PUBLIC_CATEGORIES" \
    --argjson tags "$PUBLIC_TAGS" --argjson reads "$PUBLIC_READS" \
    '.posts == $posts and .categories == $categories and .tags == $tags and .totalReads == $reads' >/dev/null
[[ "$(mysql -uroot -N information_schema -e "SELECT IS_NULLABLE FROM COLUMNS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'posts' AND COLUMN_NAME = 'cover_image_url';")" == "NO" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE cover_image_url IS NULL OR TRIM(cover_image_url) = '';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM TABLES WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'newsletter_unsubscribe_tokens';")" == "1" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_public_page';")" == "5" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT IS_NULLABLE FROM COLUMNS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND COLUMN_NAME = 'pinned';")" == "NO" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'user_accounts' AND INDEX_NAME = 'idx_users_created_id';")" == "2" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'user_accounts' AND INDEX_NAME = 'idx_users_role_enabled_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'post_revisions' AND INDEX_NAME = 'idx_revisions_post_created_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'post_revisions' AND INDEX_NAME = 'idx_revisions_post_created';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'audit_logs' AND INDEX_NAME = 'idx_audit_created_id';")" == "2" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'audit_logs' AND INDEX_NAME = 'idx_audit_created';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_user_created_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_user';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'post_likes' AND INDEX_NAME = 'idx_post_likes_user_created_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'post_likes' AND INDEX_NAME = 'idx_post_likes_user_created';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'post_bookmarks' AND INDEX_NAME = 'idx_post_bookmarks_user_created_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'post_bookmarks' AND INDEX_NAME = 'idx_post_bookmarks_user_created';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'auth_tokens' AND INDEX_NAME = 'idx_auth_tokens_user_active_created_id';")" == "4" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'auth_tokens' AND INDEX_NAME = 'idx_auth_tokens_user';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_admin_created_id';")" == "2" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_admin_status_created_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_admin_post_created_id';")" == "3" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'comments' AND INDEX_NAME = 'idx_comments_post';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'newsletter_subscriptions' AND INDEX_NAME = 'idx_newsletter_status_id';")" == "2" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'posts' AND INDEX_NAME = 'idx_posts_publication_id';")" == "4" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'posts' AND INDEX_NAME = 'idx_posts_publication';")" == "0" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'posts' AND INDEX_NAME = 'idx_posts_admin_created_id';")" == "2" ]]
[[ "$(mysql -uroot -N information_schema -e "SELECT COUNT(*) FROM STATISTICS WHERE TABLE_SCHEMA = '$TEST_DATABASE' AND TABLE_NAME = 'posts' AND INDEX_NAME = 'idx_posts_scheduled_due';")" == "3" ]]

CHECK_PHASE="disabled newsletter behavior"
NEWSLETTER_EMAIL="integration-newsletter@example.test"
[[ "$(curl --silent --output /dev/null --write-out '%{http_code}' -H 'Content-Type: application/json' \
  -d "{\"email\":\"$NEWSLETTER_EMAIL\",\"acceptedPrivacy\":true,\"website\":\"\"}" \
  http://127.0.0.1:18080/api/subscriptions)" == "503" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM newsletter_subscriptions WHERE email = '$NEWSLETTER_EMAIL';")" == "0" ]]

CHECK_PHASE="durable newsletter unsubscribe links"
UNSUBSCRIBE_TOKEN_OLD="integration-unsubscribe-old"
UNSUBSCRIBE_TOKEN_NEW="integration-unsubscribe-new"
UNSUBSCRIBE_HASH_OLD="$(printf '%s' "$UNSUBSCRIBE_TOKEN_OLD" | sha256sum | cut -d ' ' -f 1)"
UNSUBSCRIBE_HASH_NEW="$(printf '%s' "$UNSUBSCRIBE_TOKEN_NEW" | sha256sum | cut -d ' ' -f 1)"
mysql -uroot "$TEST_DATABASE" -e "INSERT INTO newsletter_subscriptions (email, status, consent_at, confirmed_at, created_at, updated_at) VALUES ('$NEWSLETTER_EMAIL', 'ACTIVE', NOW(), NOW(), NOW(), NOW()); SET @subscription_id = LAST_INSERT_ID(); INSERT INTO newsletter_unsubscribe_tokens (subscription_id, token_hash, created_at) VALUES (@subscription_id, '$UNSUBSCRIBE_HASH_OLD', NOW()), (@subscription_id, '$UNSUBSCRIBE_HASH_NEW', NOW());"
curl --fail --silent -X POST -H 'Content-Type: application/json' \
  -d "{\"token\":\"$UNSUBSCRIBE_TOKEN_OLD\"}" \
  http://127.0.0.1:18080/api/subscriptions/unsubscribe >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM newsletter_subscriptions WHERE email = '$NEWSLETTER_EMAIL' AND status = 'UNSUBSCRIBED' AND unsubscribed_at IS NOT NULL;")" == "1" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM newsletter_unsubscribe_tokens t JOIN newsletter_subscriptions s ON t.subscription_id = s.id WHERE s.email = '$NEWSLETTER_EMAIL';")" == "0" ]]

CHECK_PHASE="member registration"
MEMBER_SUFFIX="$(date +%s)"
MEMBER_USERNAME="member$MEMBER_SUFFIX"
MEMBER_EMAIL="$MEMBER_USERNAME@example.test"
MEMBER_PASSWORD="CodexMember!2026"
REGISTER_STATUS="$(curl --silent --output "$MEMBER_RESPONSE" --write-out '%{http_code}' \
  --cookie-jar "$MEMBER_COOKIE" \
  -H 'Content-Type: application/json' \
  -d "{\"username\":\"$MEMBER_USERNAME\",\"displayName\":\"联调会员\",\"email\":\"$MEMBER_EMAIL\",\"password\":\"$MEMBER_PASSWORD\",\"website\":\"\",\"acceptedTerms\":true}" \
  http://127.0.0.1:18080/api/auth/register)"
[[ "$REGISTER_STATUS" == "201" ]]
jq -e '.user.role == "USER" and .user.displayName == "联调会员"' "$MEMBER_RESPONSE" >/dev/null
MEMBER_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM user_accounts WHERE username = '$MEMBER_USERNAME';")"
[[ -n "$MEMBER_ID" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM user_accounts WHERE id = $MEMBER_ID AND privacy_accepted_at IS NOT NULL AND privacy_version = '2026-08-01';")" == "1" ]]

CHECK_PHASE="email verification"
VERIFY_TOKEN="integration-email-$MEMBER_SUFFIX"
VERIFY_HASH="$(printf '%s' "$VERIFY_TOKEN" | sha256sum | cut -d ' ' -f 1)"
mysql -uroot "$TEST_DATABASE" -e "INSERT INTO account_action_tokens (user_id, token_type, token_hash, expires_at, created_at) VALUES ($MEMBER_ID, 'EMAIL_VERIFICATION', '$VERIFY_HASH', DATE_ADD(NOW(), INTERVAL 30 MINUTE), NOW());"
curl --fail --silent -X POST -H 'Content-Type: application/json' \
  -d "{\"token\":\"$VERIFY_TOKEN\"}" http://127.0.0.1:18080/api/auth/email/verify >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM user_accounts WHERE id = $MEMBER_ID AND email_verified_at IS NOT NULL;")" == "1" ]]

CHECK_PHASE="password recovery"
FORGOT_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' -X POST \
  -H 'Content-Type: application/json' -d '{"email":"missing@example.test","website":""}' \
  http://127.0.0.1:18080/api/auth/password/forgot)"
[[ "$FORGOT_STATUS" == "202" ]]
RESET_TOKEN="integration-reset-$MEMBER_SUFFIX"
RESET_HASH="$(printf '%s' "$RESET_TOKEN" | sha256sum | cut -d ' ' -f 1)"
NEW_MEMBER_PASSWORD="CodexMember!Recovered2026"
mysql -uroot "$TEST_DATABASE" -e "INSERT INTO account_action_tokens (user_id, token_type, token_hash, expires_at, created_at) VALUES ($MEMBER_ID, 'PASSWORD_RESET', '$RESET_HASH', DATE_ADD(NOW(), INTERVAL 30 MINUTE), NOW());"
curl --fail --silent -X POST -H 'Content-Type: application/json' \
  -d "{\"token\":\"$RESET_TOKEN\",\"newPassword\":\"$NEW_MEMBER_PASSWORD\"}" \
  http://127.0.0.1:18080/api/auth/password/reset >/dev/null
[[ "$(curl --silent --output /dev/null --write-out '%{http_code}' --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/auth/me)" == "401" ]]
mysql -uroot "$TEST_DATABASE" -e "
  INSERT INTO auth_tokens (
    token_hash, user_id, expires_at, created_at, revoked_at, ip_address, user_agent, last_used_at
  )
  WITH RECURSIVE session_number(value) AS (
    SELECT 1
    UNION ALL
    SELECT value + 1 FROM session_number WHERE value < 25
  )
  SELECT SHA2(CONCAT('integration-session-cap-$MEMBER_SUFFIX-', value), 256), $MEMBER_ID,
    DATE_ADD(NOW(), INTERVAL 7 DAY), DATE_SUB(NOW(), INTERVAL value SECOND), NULL,
    '192.0.2.20', CONCAT('integration-session-cap-', value), DATE_SUB(NOW(), INTERVAL value SECOND)
  FROM session_number;
"
curl --fail --silent --cookie-jar "$MEMBER_COOKIE" -H 'Content-Type: application/json' \
  -d "{\"username\":\"$MEMBER_USERNAME\",\"password\":\"$NEW_MEMBER_PASSWORD\",\"otp\":\"\"}" \
  http://127.0.0.1:18080/api/auth/login > "$MEMBER_RESPONSE"
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM auth_tokens WHERE user_id = $MEMBER_ID AND revoked_at IS NULL AND expires_at > NOW();")" == "20" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM auth_tokens WHERE user_id = $MEMBER_ID AND user_agent LIKE 'integration-session-cap-%' AND revoked_at IS NULL;")" == "19" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM auth_tokens WHERE user_id = $MEMBER_ID AND user_agent LIKE 'integration-session-cap-%' AND revoked_at IS NOT NULL;")" == "6" ]]
mysql -uroot "$TEST_DATABASE" -e "DELETE FROM auth_tokens WHERE user_id = $MEMBER_ID AND user_agent LIKE 'integration-session-cap-%';"
MEMBER_PASSWORD="$NEW_MEMBER_PASSWORD"
mysql -uroot "$TEST_DATABASE" -e "
  SET @comment_time = DATE_ADD(NOW(), INTERVAL 1 MINUTE);
  INSERT INTO comments (post_id, parent_id, reply_notifications, author_name, email, content, status, created_at, reviewed_at, user_id)
    VALUES (1, NULL, 0, '稳定分页 A', NULL, 'integration-stable-a-$MEMBER_SUFFIX', 'PENDING', @comment_time, NULL, NULL);
  INSERT INTO comments (post_id, parent_id, reply_notifications, author_name, email, content, status, created_at, reviewed_at, user_id)
    VALUES (1, NULL, 0, '稳定分页 B', NULL, 'integration-stable-b-$MEMBER_SUFFIX', 'PENDING', @comment_time, NULL, NULL);
"
STABLE_COMMENT_A_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM comments WHERE content = 'integration-stable-a-$MEMBER_SUFFIX';")"
STABLE_COMMENT_B_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM comments WHERE content = 'integration-stable-b-$MEMBER_SUFFIX';")"

ADMIN_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' \
  --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/stats)"
[[ "$ADMIN_STATUS" == "403" ]]
TAXONOMY_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' \
  --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/taxonomy)"
[[ "$TAXONOMY_STATUS" == "403" ]]
AUDIT_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' \
  --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/audit)"
[[ "$AUDIT_STATUS" == "403" ]]
COMMENT_ADMIN_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' \
  --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/comments)"
[[ "$COMMENT_ADMIN_STATUS" == "403" ]]
USER_LIST_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' \
  --cookie "$MEMBER_COOKIE" 'http://127.0.0.1:18080/api/users?page=0&size=12')"
[[ "$USER_LIST_STATUS" == "403" ]]
POST_ADMIN_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' \
  --cookie "$MEMBER_COOKIE" 'http://127.0.0.1:18080/api/admin/posts?page=0&size=12')"
[[ "$POST_ADMIN_STATUS" == "403" ]]

CHECK_PHASE="admin aggregate stats"
mysql -uroot "$TEST_DATABASE" -e "UPDATE user_accounts SET role = 'ADMIN' WHERE id = $MEMBER_ID;"
ADMIN_ACTIVE_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE status IS NULL OR status <> 'TRASHED';")"
ADMIN_PUBLISHED_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE status IS NULL OR status = 'PUBLISHED';")"
ADMIN_DRAFT_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE status = 'DRAFT';")"
ADMIN_SCHEDULED_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE status = 'SCHEDULED';")"
ADMIN_TRASHED_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE status = 'TRASHED';")"
ADMIN_CATEGORIES="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(DISTINCT COALESCE(NULLIF(TRIM(category), ''), '未分类')) FROM posts WHERE status IS NULL OR status <> 'TRASHED';")"
ADMIN_TAGS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(DISTINCT relation.tag_id) FROM posts post JOIN post_tags relation ON relation.post_id = post.id WHERE post.status IS NULL OR post.status <> 'TRASHED';")"
ADMIN_FEATURED_POSTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE featured = 1;")"
ADMIN_TOTAL_READS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COALESCE(SUM(view_count), 0) FROM posts;")"
ADMIN_COMMENTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM comments;")"
ADMIN_PENDING_COMMENTS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM comments WHERE status = 'PENDING';")"
ADMIN_USERS="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM user_accounts;")"
curl --fail --silent --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/stats \
  | jq -e --argjson posts "$ADMIN_ACTIVE_POSTS" --argjson published "$ADMIN_PUBLISHED_POSTS" \
    --argjson drafts "$ADMIN_DRAFT_POSTS" --argjson scheduled "$ADMIN_SCHEDULED_POSTS" \
    --argjson trashed "$ADMIN_TRASHED_POSTS" --argjson categories "$ADMIN_CATEGORIES" \
    --argjson tags "$ADMIN_TAGS" --argjson featured "$ADMIN_FEATURED_POSTS" \
    --argjson reads "$ADMIN_TOTAL_READS" --argjson comments "$ADMIN_COMMENTS" \
    --argjson pending "$ADMIN_PENDING_COMMENTS" --argjson users "$ADMIN_USERS" \
    '.posts == $posts and .publishedPosts == $published and .draftPosts == $drafts
      and .scheduledPosts == $scheduled and .trashedPosts == $trashed
      and .categories == $categories and .tags == $tags and .featuredPosts == $featured
      and .totalReads == $reads and .comments == $comments
      and .pendingComments == $pending and .users == $users' >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/taxonomy \
  | jq -e --argjson categories "$ADMIN_CATEGORIES" --argjson tags "$ADMIN_TAGS" \
    --argjson posts "$ADMIN_ACTIVE_POSTS" \
    '(.categories | length) == $categories and (.tags | length) == $tags
      and (([.categories[].postCount] | add) // 0) == $posts' >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" 'http://127.0.0.1:18080/api/users?page=0&size=500' \
  | jq -e '.page == 0 and .size == 50 and (.content | length) <= 50 and .totalElements >= 1' >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" 'http://127.0.0.1:18080/api/admin/audit?page=-1&size=500' \
  | jq -e '.page == 0 and .size == 100 and (.content | length) <= 100' >/dev/null
for query in \
  'page=0&size=2' \
  'status=PENDING&page=0&size=2' \
  'postId=1&page=0&size=2' \
  'postId=1&status=PENDING&page=0&size=2'; do
  curl --fail --silent --cookie "$MEMBER_COOKIE" "http://127.0.0.1:18080/api/admin/comments?$query" \
    | jq -e --argjson first "$STABLE_COMMENT_B_ID" --argjson second "$STABLE_COMMENT_A_ID" \
      '.page == 0 and .size == 2 and .content[0].id == $first and .content[1].id == $second' >/dev/null
done
curl --fail --silent --cookie "$MEMBER_COOKIE" 'http://127.0.0.1:18080/api/admin/comments?page=-1&size=500' \
  | jq -e '.page == 0 and .size == 50 and (.content | length) <= 50' >/dev/null
CHECK_PHASE="pinned public comments"
curl --fail --silent --cookie "$MEMBER_COOKIE" -X PUT -H 'Content-Type: application/json' \
  -d '{"status":"APPROVED"}' "http://127.0.0.1:18080/api/admin/comments/$STABLE_COMMENT_A_ID" >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" -X POST \
  "http://127.0.0.1:18080/api/admin/comments/$STABLE_COMMENT_A_ID/pin?value=true" \
  | jq -e '.pinned == true and .status == "APPROVED"' >/dev/null
curl --fail --silent 'http://127.0.0.1:18080/api/posts/1/comments?page=0&size=50' \
  | jq -e --argjson pinned "$STABLE_COMMENT_A_ID" '.content[0].id == $pinned and .content[0].pinned == true' >/dev/null
curl --fail --silent --get --cookie "$MEMBER_COOKIE" \
  --data-urlencode 'category=IntegrationStablePaging' \
  --data-urlencode 'page=0' \
  --data-urlencode 'size=2' \
  http://127.0.0.1:18080/api/admin/posts \
  | jq -e --argjson first "$STABLE_POST_B_ID" --argjson second "$STABLE_POST_A_ID" \
    '.page == 0 and .size == 2 and .content[0].id == $first and .content[1].id == $second' >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" \
  'http://127.0.0.1:18080/api/admin/posts?page=-1&size=500' \
  | jq -e '.page == 0 and .size == 50 and (.content | length) <= 50' >/dev/null

if [[ "${BLOG_INTEGRATION_BROWSER:-false}" == "true" ]]; then
  CHECK_PHASE="authenticated browser regression"
  BROWSER_BASE_URL="${BLOG_INTEGRATION_BROWSER_BASE_URL:-http://127.0.0.1:15174}"
  for attempt in {1..30}; do
    if curl --noproxy '*' --fail --silent --max-time 2 "$BROWSER_BASE_URL/" >/dev/null; then
      break
    fi
    if [[ "$attempt" == 30 ]]; then
      echo "Browser test frontend is unavailable at $BROWSER_BASE_URL" >&2
      exit 1
    fi
    sleep 1
  done
  env \
    BLOG_BASE_URL="$BROWSER_BASE_URL" \
    BLOG_ADMIN_USERNAME="$MEMBER_USERNAME" \
    BLOG_ADMIN_PASSWORD="$MEMBER_PASSWORD" \
    npm --prefix "$PROJECT_ROOT/frontend" run test:e2e:full
fi

CHECK_PHASE="bounded taxonomy mutations"
mysql -uroot "$TEST_DATABASE" -e "
  INSERT INTO posts (
    slug, title, summary, content, author, category, tags, cover_image_url,
    featured, reading_minutes, view_count, status, published_at, scheduled_at, created_at, updated_at
  )
  WITH RECURSIVE sequence_number(value) AS (
    SELECT 1
    UNION ALL
    SELECT value + 1 FROM sequence_number WHERE value < 501
  )
  SELECT CONCAT('integration-taxonomy-batch-', value), CONCAT('Integration taxonomy batch ', value),
    'Taxonomy batch fixture', 'Taxonomy batch fixture', 'Integration', 'IntegrationBatchCategory', '',
    '/images/hero-anime-blue.jpg', 0, 1, 0, 'DRAFT', NULL, NULL, NOW(), NOW()
  FROM sequence_number;
"
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE category = 'IntegrationBatchCategory';")" == "501" ]]
curl --fail --silent --cookie "$MEMBER_COOKIE" -H 'Content-Type: application/json' \
  -d '{"source":"IntegrationBatchCategory","target":"IntegrationBatchRenamed"}' \
  http://127.0.0.1:18080/api/admin/taxonomy/categories/rename >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE category = 'IntegrationBatchRenamed';")" == "501" ]]
curl --fail --silent --cookie "$MEMBER_COOKIE" -H 'Content-Type: application/json' \
  -d '{"source":"IntegrationBatchRenamed","fallback":"IntegrationBatchFallback"}' \
  http://127.0.0.1:18080/api/admin/taxonomy/categories/delete >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE category = 'IntegrationBatchFallback';")" == "501" ]]
mysql -uroot "$TEST_DATABASE" -e "
  INSERT INTO tags (name, normalized_name) VALUES ('IntegrationBatchTag', 'integrationbatchtag')
    ON DUPLICATE KEY UPDATE id = LAST_INSERT_ID(id), name = VALUES(name);
  SET @batch_tag_id = LAST_INSERT_ID();
  UPDATE posts SET tags = 'IntegrationBatchTag'
    WHERE slug IN ('integration-taxonomy-batch-1', 'integration-taxonomy-batch-2');
  INSERT INTO post_tags (post_id, tag_id)
    SELECT id, @batch_tag_id FROM posts
    WHERE slug IN ('integration-taxonomy-batch-1', 'integration-taxonomy-batch-2');
"
curl --fail --silent --cookie "$MEMBER_COOKIE" -H 'Content-Type: application/json' \
  -d '{"source":"IntegrationBatchTag","target":"IntegrationBatchTagRenamed"}' \
  http://127.0.0.1:18080/api/admin/taxonomy/tags/rename >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE tags = 'IntegrationBatchTagRenamed';")" == "2" ]]
curl --fail --silent --cookie "$MEMBER_COOKIE" -H 'Content-Type: application/json' \
  -d '{"source":"IntegrationBatchTagRenamed"}' \
  http://127.0.0.1:18080/api/admin/taxonomy/tags/delete >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM posts WHERE slug IN ('integration-taxonomy-batch-1', 'integration-taxonomy-batch-2') AND tags = '';")" == "2" ]]
mysql -uroot "$TEST_DATABASE" -e "
  DELETE FROM posts WHERE slug LIKE 'integration-taxonomy-batch-%';
  DELETE FROM tags WHERE normalized_name IN ('integrationbatchtag', 'integrationbatchtagrenamed');
"

CHECK_PHASE="serialized enabled-admin mutations"
TEMP_ADMIN_USERNAME="integrationadmin$MEMBER_SUFFIX"
TEMP_ADMIN_RESPONSE="$(curl --fail --silent --cookie "$MEMBER_COOKIE" -H 'Content-Type: application/json' \
  -d "{\"username\":\"$TEMP_ADMIN_USERNAME\",\"displayName\":\"并发约束管理员\",\"email\":null,\"password\":\"CodexAdmin!2026\",\"role\":\"ADMIN\",\"enabled\":true}" \
  http://127.0.0.1:18080/api/users)"
TEMP_ADMIN_ID="$(jq -r '.id' <<< "$TEMP_ADMIN_RESPONSE")"
curl --fail --silent --cookie "$MEMBER_COOKIE" -X PUT -H 'Content-Type: application/json' \
  -d '{"displayName":null,"email":null,"password":null,"role":null,"enabled":false}' \
  "http://127.0.0.1:18080/api/users/$TEMP_ADMIN_ID" \
  | jq -e '.role == "ADMIN" and .enabled == false' >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" -X DELETE \
  "http://127.0.0.1:18080/api/users/$TEMP_ADMIN_ID" >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM user_accounts WHERE id = $TEMP_ADMIN_ID;")" == "0" ]]

CHECK_PHASE="admin analytics"
curl --fail --silent --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/admin/stats/analytics \
  | jq -e '.trend | length == 30' >/dev/null
COVER_VALIDATION_STATUS="$(curl --silent --output /dev/null --write-out '%{http_code}' --cookie "$MEMBER_COOKIE" \
  -H 'Content-Type: application/json' \
  -d '{"title":"无封面测试","summary":"验证封面必填","content":"验证正文","author":"Admin","category":"测试","tags":"测试","coverImageUrl":"","featured":false,"status":"DRAFT","scheduledAt":null}' \
  http://127.0.0.1:18080/api/admin/posts)"
[[ "$COVER_VALIDATION_STATUS" == "400" ]]
CHECK_PHASE="revision ownership"
curl --fail --silent --cookie "$MEMBER_COOKIE" \
  http://127.0.0.1:18080/api/admin/posts/1 > "$ADMIN_POST_RESPONSE"
jq '{slug, title, summary, content, author, category, tags, coverImageUrl, featured, status, scheduledAt}' \
  "$ADMIN_POST_RESPONSE" > "$ADMIN_POST_REQUEST"
curl --fail --silent --cookie "$MEMBER_COOKIE" -X PUT \
  -H 'Content-Type: application/json' --data-binary "@$ADMIN_POST_REQUEST" \
  http://127.0.0.1:18080/api/admin/posts/1 >/dev/null
curl --fail --silent --cookie "$MEMBER_COOKIE" -X PUT \
  -H 'Content-Type: application/json' --data-binary "@$ADMIN_POST_REQUEST" \
  http://127.0.0.1:18080/api/admin/posts/1 >/dev/null
REVISION_PAGE_ZERO="$(curl --fail --silent --cookie "$MEMBER_COOKIE" \
  'http://127.0.0.1:18080/api/admin/posts/1/revisions?page=0&size=1')"
REVISION_PAGE_ONE="$(curl --fail --silent --cookie "$MEMBER_COOKIE" \
  'http://127.0.0.1:18080/api/admin/posts/1/revisions?page=1&size=1')"
jq -e '.page == 0 and .size == 1 and .totalElements >= 2 and (.content | length) == 1 and (.content[0] | has("content") | not)' \
  <<< "$REVISION_PAGE_ZERO" >/dev/null
jq -e '.page == 1 and .size == 1 and (.content | length) == 1' <<< "$REVISION_PAGE_ONE" >/dev/null
[[ "$(jq -r '.content[0].id' <<< "$REVISION_PAGE_ZERO")" -gt "$(jq -r '.content[0].id' <<< "$REVISION_PAGE_ONE")" ]]
curl --fail --silent --cookie "$MEMBER_COOKIE" \
  'http://127.0.0.1:18080/api/admin/posts/1/revisions?page=0&size=500' \
  | jq -e '.page == 0 and .size == 30 and (.content | length) <= 30' >/dev/null
mysql -uroot "$TEST_DATABASE" -e "UPDATE user_accounts SET role = 'USER' WHERE id = $MEMBER_ID;"
[[ "$(curl --silent --output /dev/null --write-out '%{http_code}' --cookie "$MEMBER_COOKIE" \
  'http://127.0.0.1:18080/api/admin/posts/1/revisions?page=0&size=10')" == "403" ]]

CHECK_PHASE="likes and bookmarks"
LIKE_STATUSES="$(seq 1 8 | xargs -P 8 -I{} curl --silent --output /dev/null --write-out '%{http_code}\n' \
  --cookie "$MEMBER_COOKIE" -H 'X-Integration-Attempt: {}' -X POST \
  http://127.0.0.1:18080/api/posts/1/like)"
[[ "$(grep -c '^200$' <<< "$LIKE_STATUSES")" == "8" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM post_likes WHERE post_id = 1 AND user_id = $MEMBER_ID;")" == "1" ]]
curl --fail --silent --cookie "$MEMBER_COOKIE" \
  http://127.0.0.1:18080/api/posts/1/engagement | jq -e '.liked == true and .likeCount >= 1' >/dev/null
BOOKMARK_STATUSES="$(seq 1 8 | xargs -P 8 -I{} curl --silent --output /dev/null --write-out '%{http_code}\n' \
  --cookie "$MEMBER_COOKIE" -H 'X-Integration-Attempt: {}' -X POST \
  http://127.0.0.1:18080/api/posts/1/bookmark)"
[[ "$(grep -c '^200$' <<< "$BOOKMARK_STATUSES")" == "8" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM post_bookmarks WHERE post_id = 1 AND user_id = $MEMBER_ID;")" == "1" ]]
curl --fail --silent --cookie "$MEMBER_COOKIE" \
  http://127.0.0.1:18080/api/account/bookmarks | jq -e '.totalElements == 1 and .content[0].post.id == 1' >/dev/null

CHECK_PHASE="member comments"
curl --fail --silent --cookie "$MEMBER_COOKIE" \
  -H 'Content-Type: application/json' \
  -d '{"authorName":"伪造昵称","email":"spoof@example.test","notifyReplies":true,"content":"会员联调评论","website":""}' \
  http://127.0.0.1:18080/api/posts/1/comments >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM comments c JOIN user_accounts u ON c.user_id = u.id WHERE u.username = '$MEMBER_USERNAME' AND c.author_name = '联调会员' AND c.email IS NULL AND c.reply_notifications = 0;")" == "1" ]]

CHECK_PHASE="lightweight active session queries"
SESSION_HASH_A="$(printf '%s' "integration-session-a-$MEMBER_SUFFIX" | sha256sum | cut -d ' ' -f 1)"
SESSION_HASH_B="$(printf '%s' "integration-session-b-$MEMBER_SUFFIX" | sha256sum | cut -d ' ' -f 1)"
SESSION_HASH_REVOKED="$(printf '%s' "integration-session-revoked-$MEMBER_SUFFIX" | sha256sum | cut -d ' ' -f 1)"
SESSION_HASH_EXPIRED="$(printf '%s' "integration-session-expired-$MEMBER_SUFFIX" | sha256sum | cut -d ' ' -f 1)"
mysql -uroot "$TEST_DATABASE" -e "
  SET @created = DATE_ADD(NOW(), INTERVAL 1 MINUTE);
  INSERT INTO auth_tokens (token_hash, user_id, expires_at, created_at, revoked_at, ip_address, user_agent, last_used_at)
    VALUES ('$SESSION_HASH_A', $MEMBER_ID, DATE_ADD(NOW(), INTERVAL 7 DAY), @created, NULL, '192.0.2.10', 'integration-a', @created);
  INSERT INTO auth_tokens (token_hash, user_id, expires_at, created_at, revoked_at, ip_address, user_agent, last_used_at)
    VALUES ('$SESSION_HASH_B', $MEMBER_ID, DATE_ADD(NOW(), INTERVAL 7 DAY), @created, NULL, '192.0.2.11', 'integration-b', @created);
  INSERT INTO auth_tokens (token_hash, user_id, expires_at, created_at, revoked_at, ip_address, user_agent, last_used_at)
    VALUES ('$SESSION_HASH_REVOKED', $MEMBER_ID, DATE_ADD(NOW(), INTERVAL 7 DAY), @created, NOW(), '192.0.2.12', 'integration-revoked', @created);
  INSERT INTO auth_tokens (token_hash, user_id, expires_at, created_at, revoked_at, ip_address, user_agent, last_used_at)
    VALUES ('$SESSION_HASH_EXPIRED', $MEMBER_ID, DATE_SUB(NOW(), INTERVAL 1 DAY), @created, NULL, '192.0.2.13', 'integration-expired', @created);
"
SESSION_A_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM auth_tokens WHERE token_hash = '$SESSION_HASH_A';")"
SESSION_B_ID="$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT id FROM auth_tokens WHERE token_hash = '$SESSION_HASH_B';")"
curl --fail --silent --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/auth/sessions \
  | jq -e --argjson first "$SESSION_B_ID" --argjson second "$SESSION_A_ID" \
    'length == 3 and .[0].id == $first and .[1].id == $second
      and ([.[] | select(.current == true)] | length) == 1
      and all(.[]; .userAgent != "integration-revoked" and .userAgent != "integration-expired")' >/dev/null

CHECK_PHASE="account data export"
curl --fail --silent --cookie "$MEMBER_COOKIE" http://127.0.0.1:18080/api/account/export \
  | jq -e --arg username "$MEMBER_USERNAME" --argjson first "$SESSION_B_ID" --argjson second "$SESSION_A_ID" \
    '.profile.username == $username and (.likes | length) == 1 and (.bookmarks | length) == 1
      and (.comments | length) == 1 and .comments[0].postId == 1
      and .comments[0].postTitle != "" and .comments[0].status == "PENDING"
      and (.sessions | length) == 3 and .sessions[0].id == $first and .sessions[1].id == $second' >/dev/null

CHECK_PHASE="account deletion"
curl --fail --silent --cookie "$MEMBER_COOKIE" -X DELETE \
  -H 'Content-Type: application/json' \
  -d "{\"password\":\"$MEMBER_PASSWORD\"}" \
  http://127.0.0.1:18080/api/account >/dev/null
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM user_accounts WHERE username = '$MEMBER_USERNAME';")" == "0" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM comments WHERE content = '会员联调评论' AND user_id IS NULL AND author_name = '已注销用户' AND email IS NULL;")" == "1" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM post_likes l LEFT JOIN user_accounts u ON l.user_id = u.id WHERE u.id IS NULL;")" == "0" ]]
[[ "$(mysql -uroot -N "$TEST_DATABASE" -e "SELECT COUNT(*) FROM post_revisions WHERE editor_id IS NULL;")" -ge "1" ]]
CHECK_PHASE="discovery and SEO"
SITEMAP_INDEX="$(curl --fail --silent http://127.0.0.1:18080/sitemap.xml)"
STATIC_SITEMAP="$(curl --fail --silent http://127.0.0.1:18080/sitemaps/static.xml)"
POST_SITEMAP="$(curl --fail --silent http://127.0.0.1:18080/sitemaps/posts-1.xml)"
CATEGORY_SITEMAP="$(curl --fail --silent http://127.0.0.1:18080/sitemaps/categories-1.xml)"
TAG_SITEMAP="$(curl --fail --silent http://127.0.0.1:18080/sitemaps/tags-1.xml)"
AUTHOR_SITEMAP="$(curl --fail --silent http://127.0.0.1:18080/sitemaps/authors-1.xml)"
RSS_BODY="$(curl --fail --silent http://127.0.0.1:18080/rss.xml)"
grep -q '<sitemapindex' <<< "$SITEMAP_INDEX"
grep -q '/sitemaps/static.xml' <<< "$SITEMAP_INDEX"
grep -q '/sitemaps/posts-1.xml' <<< "$SITEMAP_INDEX"
grep -q '/sitemaps/categories-1.xml' <<< "$SITEMAP_INDEX"
grep -q '/sitemaps/tags-1.xml' <<< "$SITEMAP_INDEX"
grep -q '/sitemaps/authors-1.xml' <<< "$SITEMAP_INDEX"
grep -q '<urlset' <<< "$STATIC_SITEMAP"
grep -q '/archives' <<< "$STATIC_SITEMAP"
grep -q '/posts/' <<< "$POST_SITEMAP"
grep -q '/categories/' <<< "$CATEGORY_SITEMAP"
grep -q '/tags/' <<< "$TAG_SITEMAP"
grep -q '/authors/' <<< "$AUTHOR_SITEMAP"
[[ "$(grep -o '<url>' <<< "$POST_SITEMAP" | wc -l)" -le 50000 ]]
[[ "$(curl --silent --output /dev/null --write-out '%{http_code}' http://127.0.0.1:18080/sitemaps/posts-999999.xml)" == "404" ]]
grep -q '<rss' <<< "$RSS_BODY"
[[ "$(grep -o '<item>' <<< "$RSS_BODY" | wc -l)" -le 20 ]]
[[ "$(curl --fail --silent http://127.0.0.1:18080/feed.xml)" == "$RSS_BODY" ]]
curl --fail --silent --dump-header - --output /dev/null http://127.0.0.1:18080/sitemap.xml \
  | tr -d '\r' | grep -Eiq '^Cache-Control:.*max-age=900.*public'
curl --fail --silent --dump-header - --output /dev/null http://127.0.0.1:18080/sitemaps/posts-1.xml \
  | tr -d '\r' | grep -Eiq '^Cache-Control:.*max-age=900.*public'
curl --fail --silent --dump-header - --output /dev/null http://127.0.0.1:18080/rss.xml \
  | tr -d '\r' | grep -Eiq '^Cache-Control:.*max-age=900.*public'
curl --fail --silent http://127.0.0.1:18080/posts/1 > "$ARTICLE_HTML"
grep -q 'application/ld+json' "$ARTICLE_HTML"
grep -q 'BreadcrumbList' "$ARTICLE_HTML"
[[ "$(grep -c '<link rel="canonical"' "$ARTICLE_HTML")" == 1 ]]
[[ "$(grep -c '<meta property="og:title"' "$ARTICLE_HTML")" == 1 ]]
grep -q '<div id="app"><main><article><h1>' "$ARTICLE_HTML"
CATEGORY="$(curl --fail --silent 'http://127.0.0.1:18080/api/posts/1?track=false' | jq -r '.category')"
CATEGORY_PATH="$(jq -rn --arg value "$CATEGORY" '$value | @uri')"
curl --fail --silent "http://127.0.0.1:18080/categories/$CATEGORY_PATH" | grep -q 'Article archive\|分类：'
grep -q '/categories/' <<< "$CATEGORY_SITEMAP"
curl --fail --silent http://127.0.0.1:18080/archives | grep -q '文章归档'
curl --fail --silent http://127.0.0.1:18080/archives/2001/1 | grep -q '2001 年 1 月文章归档'
curl --fail --silent http://127.0.0.1:18080/authors/Integration | grep -q '作者：Integration'

echo "Integration checks passed"
