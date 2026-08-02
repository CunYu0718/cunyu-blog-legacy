ALTER TABLE post_revisions
    DROP INDEX idx_revisions_post_created,
    ADD INDEX idx_revisions_post_created_id (post_id, created_at, id);
