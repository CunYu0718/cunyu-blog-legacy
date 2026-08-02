package com.example.blog.subscription;

import com.example.blog.auth.SecureTokenCodec;
import com.example.blog.post.PostPublishedEvent;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NewsletterPublicationListener {
    private final NewsletterSubscriptionRepository repository;
    private final NewsletterUnsubscribeTokenRepository unsubscribeTokenRepository;
    private final NewsletterMailService mailService;
    private final SecureTokenCodec tokenCodec;
    private final EntityManager entityManager;
    private final int recipientBatchSize;

    public NewsletterPublicationListener(
            NewsletterSubscriptionRepository repository,
            NewsletterUnsubscribeTokenRepository unsubscribeTokenRepository,
            NewsletterMailService mailService,
            SecureTokenCodec tokenCodec,
            EntityManager entityManager,
            @Value("${blog.newsletter.recipient-batch-size:500}") int recipientBatchSize
    ) {
        this.repository = repository;
        this.unsubscribeTokenRepository = unsubscribeTokenRepository;
        this.mailService = mailService;
        this.tokenCodec = tokenCodec;
        this.entityManager = entityManager;
        this.recipientBatchSize = Math.min(Math.max(1, recipientBatchSize), 1000);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void published(PostPublishedEvent post) {
        if (!mailService.isEnabled()) return;
        long afterId = 0;
        Pageable limit = PageRequest.of(0, recipientBatchSize);
        while (true) {
            List<NewsletterRecipient> recipients = repository.findActiveRecipientsAfter(
                    SubscriptionStatus.ACTIVE, afterId, limit
            );
            if (recipients.isEmpty()) return;
            recipients.forEach(recipient -> {
                String token = tokenCodec.generateToken();
                unsubscribeTokenRepository.save(NewsletterUnsubscribeToken.issue(
                        repository.getReferenceById(recipient.id()), tokenCodec.hash(token)
                ));
                mailService.sendPublication(recipient.email(), token, post);
            });
            entityManager.flush();
            entityManager.clear();
            if (recipients.size() < recipientBatchSize) return;
            afterId = recipients.get(recipients.size() - 1).id();
        }
    }
}
