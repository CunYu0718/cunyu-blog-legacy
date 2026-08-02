package com.example.blog.subscription;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NewsletterUnsubscribeTokenRepository extends JpaRepository<NewsletterUnsubscribeToken, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from NewsletterUnsubscribeToken token join fetch token.subscription where token.tokenHash = :hash")
    Optional<NewsletterUnsubscribeToken> findForUpdate(@Param("hash") String hash);

    void deleteBySubscriptionId(Long subscriptionId);
}
