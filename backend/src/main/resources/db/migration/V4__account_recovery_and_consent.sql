ALTER TABLE user_accounts ADD COLUMN email_verified_at DATETIME(6) NULL AFTER email;
ALTER TABLE user_accounts ADD COLUMN privacy_accepted_at DATETIME(6) NULL AFTER email_verified_at;
ALTER TABLE user_accounts ADD COLUMN privacy_version VARCHAR(20) NULL AFTER privacy_accepted_at;

UPDATE user_accounts
SET email_verified_at = created_at,
    privacy_accepted_at = created_at,
    privacy_version = 'legacy-2026-08-01'
WHERE email IS NOT NULL;

CREATE TABLE account_action_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    token_type VARCHAR(30) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    consumed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_action_token_hash (token_hash),
    KEY idx_account_action_user_type (user_id, token_type),
    KEY idx_account_action_expiry (expires_at),
    CONSTRAINT fk_account_action_user FOREIGN KEY (user_id) REFERENCES user_accounts (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE totp_recovery_codes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    used_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_totp_recovery_code_hash (code_hash),
    KEY idx_totp_recovery_user (user_id),
    CONSTRAINT fk_totp_recovery_user FOREIGN KEY (user_id) REFERENCES user_accounts (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
