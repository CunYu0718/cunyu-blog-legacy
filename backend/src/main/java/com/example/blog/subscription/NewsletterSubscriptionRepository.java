package com.example.blog.subscription;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NewsletterSubscriptionRepository extends JpaRepository<NewsletterSubscription, Long> {
    Optional<NewsletterSubscription> findByEmailIgnoreCase(String email);
    Optional<NewsletterSubscription> findByConfirmationHash(String confirmationHash);
    Optional<NewsletterSubscription> findByUnsubscribeHash(String unsubscribeHash);
    @Query("""
            select new com.example.blog.subscription.NewsletterRecipient(subscription.id, subscription.email)
            from NewsletterSubscription subscription
            where subscription.status = :status and subscription.id > :afterId
            order by subscription.id
            """)
    List<NewsletterRecipient> findActiveRecipientsAfter(
            SubscriptionStatus status,
            Long afterId,
            Pageable pageable
    );
}
