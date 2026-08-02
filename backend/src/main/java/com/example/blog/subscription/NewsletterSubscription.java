package com.example.blog.subscription;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "newsletter_subscriptions")
public class NewsletterSubscription {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubscriptionStatus status;

    @Column(length = 64)
    private String confirmationHash;

    private LocalDateTime confirmationExpiresAt;

    @Column(length = 64)
    private String unsubscribeHash;

    @Column(nullable = false)
    private LocalDateTime consentAt;

    private LocalDateTime confirmedAt;
    private LocalDateTime unsubscribedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public SubscriptionStatus getStatus() { return status; }
    public void setStatus(SubscriptionStatus status) { this.status = status; }
    public String getConfirmationHash() { return confirmationHash; }
    public void setConfirmationHash(String confirmationHash) { this.confirmationHash = confirmationHash; }
    public LocalDateTime getConfirmationExpiresAt() { return confirmationExpiresAt; }
    public void setConfirmationExpiresAt(LocalDateTime value) { this.confirmationExpiresAt = value; }
    public String getUnsubscribeHash() { return unsubscribeHash; }
    public void setUnsubscribeHash(String unsubscribeHash) { this.unsubscribeHash = unsubscribeHash; }
    public void setConsentAt(LocalDateTime consentAt) { this.consentAt = consentAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }
    public LocalDateTime getUnsubscribedAt() { return unsubscribedAt; }
    public void setUnsubscribedAt(LocalDateTime unsubscribedAt) { this.unsubscribedAt = unsubscribedAt; }
}
