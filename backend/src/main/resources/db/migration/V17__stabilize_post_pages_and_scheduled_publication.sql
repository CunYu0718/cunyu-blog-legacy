CREATE INDEX idx_posts_publication_id ON posts (status, published_at, created_at, id);
DROP INDEX idx_posts_publication ON posts;

CREATE INDEX idx_posts_admin_created_id ON posts (created_at, id);
CREATE INDEX idx_posts_scheduled_due ON posts (status, scheduled_at, id);
