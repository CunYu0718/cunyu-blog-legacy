package com.example.blog.subscription;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "newsletter_unsubscribe_tokens")
public class NewsletterUnsubscribeToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_id", nullable = false)
    private NewsletterSubscription subscription;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public static NewsletterUnsubscribeToken issue(NewsletterSubscription subscription, String tokenHash) {
        NewsletterUnsubscribeToken token = new NewsletterUnsubscribeToken();
        token.subscription = subscription;
        token.tokenHash = tokenHash;
        return token;
    }

    public NewsletterSubscription getSubscription() {
        return subscription;
    }

    public String getTokenHash() {
        return tokenHash;
    }
}
