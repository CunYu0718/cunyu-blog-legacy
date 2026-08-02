ALTER TABLE posts ADD COLUMN slug VARCHAR(160) NULL AFTER id;
CREATE UNIQUE INDEX uk_posts_slug ON posts (slug);
CREATE INDEX idx_posts_publication ON posts (status, published_at, created_at);
CREATE INDEX idx_posts_category ON posts (category);

ALTER TABLE comments ADD COLUMN parent_id BIGINT NULL AFTER post_id;
CREATE INDEX idx_comments_parent ON comments (parent_id);
ALTER TABLE comments ADD CONSTRAINT fk_comments_parent FOREIGN KEY (parent_id) REFERENCES comments (id) ON DELETE SET NULL;

ALTER TABLE user_accounts ADD COLUMN totp_secret VARCHAR(64) NULL AFTER enabled;
ALTER TABLE user_accounts ADD COLUMN totp_enabled BIT NOT NULL DEFAULT 0 AFTER totp_secret;
ALTER TABLE user_accounts ADD COLUMN last_login_at DATETIME(6) NULL AFTER totp_enabled;

ALTER TABLE auth_tokens ADD COLUMN ip_address VARCHAR(64) NULL AFTER revoked_at;
ALTER TABLE auth_tokens ADD COLUMN user_agent VARCHAR(255) NULL AFTER ip_address;
ALTER TABLE auth_tokens ADD COLUMN last_used_at DATETIME(6) NULL AFTER user_agent;
UPDATE auth_tokens SET last_used_at = created_at WHERE last_used_at IS NULL;
CREATE INDEX idx_auth_tokens_expiry ON auth_tokens (expires_at);

CREATE TABLE post_revisions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    post_id BIGINT NOT NULL,
    editor_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    summary VARCHAR(240) NOT NULL,
    content TEXT NOT NULL,
    author VARCHAR(40) NOT NULL,
    category VARCHAR(40) NULL,
    tags VARCHAR(200) NULL,
    cover_image_url VARCHAR(500) NULL,
    featured BIT NOT NULL,
    status VARCHAR(20) NOT NULL,
    scheduled_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_revisions_post_created (post_id, created_at),
    CONSTRAINT fk_revisions_post FOREIGN KEY (post_id) REFERENCES posts (id) ON DELETE CASCADE,
    CONSTRAINT fk_revisions_editor FOREIGN KEY (editor_id) REFERENCES user_accounts (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE editor_drafts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    owner_id BIGINT NOT NULL,
    draft_key VARCHAR(80) NOT NULL,
    payload LONGTEXT NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_editor_draft_owner_key (owner_id, draft_key),
    CONSTRAINT fk_editor_draft_owner FOREIGN KEY (owner_id) REFERENCES user_accounts (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_id BIGINT NULL,
    actor_name VARCHAR(60) NOT NULL,
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_id VARCHAR(80) NULL,
    details VARCHAR(500) NULL,
    ip_address VARCHAR(64) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_audit_created (created_at),
    KEY idx_audit_actor (actor_id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES user_accounts (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
