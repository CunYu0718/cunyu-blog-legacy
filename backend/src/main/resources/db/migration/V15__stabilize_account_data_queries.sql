CREATE INDEX idx_comments_user_created_id ON comments (user_id, created_at, id);
DROP INDEX idx_comments_user ON comments;

CREATE INDEX idx_post_likes_user_created_id ON post_likes (user_id, created_at, id);
DROP INDEX idx_post_likes_user_created ON post_likes;

CREATE INDEX idx_post_bookmarks_user_created_id ON post_bookmarks (user_id, created_at, id);
DROP INDEX idx_post_bookmarks_user_created ON post_bookmarks;

CREATE INDEX idx_auth_tokens_user_active_created_id ON auth_tokens (user_id, revoked_at, created_at, id);
