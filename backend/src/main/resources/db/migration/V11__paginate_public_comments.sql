CREATE INDEX idx_comments_public_page ON comments (post_id, status, created_at, id);
