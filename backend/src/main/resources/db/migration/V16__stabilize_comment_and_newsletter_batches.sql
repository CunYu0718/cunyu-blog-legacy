CREATE INDEX idx_comments_admin_created_id ON comments (created_at, id);
CREATE INDEX idx_comments_admin_status_created_id ON comments (status, created_at, id);
CREATE INDEX idx_comments_admin_post_created_id ON comments (post_id, created_at, id);

CREATE INDEX idx_newsletter_status_id ON newsletter_subscriptions (status, id);
