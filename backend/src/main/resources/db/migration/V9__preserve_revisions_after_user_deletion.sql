ALTER TABLE post_revisions DROP FOREIGN KEY fk_revisions_editor;
ALTER TABLE post_revisions MODIFY editor_id BIGINT NULL;
ALTER TABLE post_revisions
    ADD CONSTRAINT fk_revisions_editor
    FOREIGN KEY (editor_id) REFERENCES user_accounts (id) ON DELETE SET NULL;
