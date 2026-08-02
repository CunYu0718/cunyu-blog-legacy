CREATE TABLE newsletter_unsubscribe_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT,
    subscription_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_newsletter_unsubscribe_token_hash (token_hash),
    KEY idx_newsletter_unsubscribe_subscription (subscription_id),
    CONSTRAINT fk_newsletter_unsubscribe_subscription
        FOREIGN KEY (subscription_id) REFERENCES newsletter_subscriptions (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO newsletter_unsubscribe_tokens (subscription_id, token_hash, created_at)
SELECT id, unsubscribe_hash, updated_at
FROM newsletter_subscriptions
WHERE unsubscribe_hash IS NOT NULL;
