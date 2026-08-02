ALTER TABLE comments
    ADD COLUMN reply_notifications BIT NOT NULL DEFAULT b'0' AFTER email;

CREATE TABLE newsletter_subscriptions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL,
    confirmation_hash VARCHAR(64) NULL,
    confirmation_expires_at DATETIME(6) NULL,
    unsubscribe_hash VARCHAR(64) NULL,
    consent_at DATETIME(6) NOT NULL,
    confirmed_at DATETIME(6) NULL,
    unsubscribed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_newsletter_email (email),
    UNIQUE KEY uk_newsletter_confirmation_hash (confirmation_hash),
    UNIQUE KEY uk_newsletter_unsubscribe_hash (unsubscribe_hash),
    KEY idx_newsletter_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
