ALTER TABLE comments ADD COLUMN pinned BIT NOT NULL DEFAULT 0 AFTER status;

DROP INDEX idx_comments_public_page ON comments;
CREATE INDEX idx_comments_public_page ON comments (post_id, status, pinned, created_at, id);
