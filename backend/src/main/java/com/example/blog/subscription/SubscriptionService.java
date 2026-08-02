package com.example.blog.subscription;

import com.example.blog.auth.SecureTokenCodec;
import com.example.blog.common.ApiException;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionService {
    private final NewsletterSubscriptionRepository repository;
    private final NewsletterUnsubscribeTokenRepository unsubscribeTokenRepository;
    private final NewsletterMailService mailService;
    private final SecureTokenCodec tokenCodec;

    public SubscriptionService(
            NewsletterSubscriptionRepository repository,
            NewsletterUnsubscribeTokenRepository unsubscribeTokenRepository,
            NewsletterMailService mailService,
            SecureTokenCodec tokenCodec
    ) {
        this.repository = repository;
        this.unsubscribeTokenRepository = unsubscribeTokenRepository;
        this.mailService = mailService;
        this.tokenCodec = tokenCodec;
    }

    @Transactional
    public void subscribe(SubscribeRequest request) {
        if (request.website() != null && !request.website().isBlank()) return;
        if (!mailService.isEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "邮件订阅暂未开放，请使用 RSS");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        NewsletterSubscription subscription = repository.findByEmailIgnoreCase(email)
                .orElseGet(NewsletterSubscription::new);
        if (subscription.getStatus() == SubscriptionStatus.ACTIVE) return;
        if (subscription.getId() != null) {
            unsubscribeTokenRepository.deleteBySubscriptionId(subscription.getId());
        }
        String confirmationToken = tokenCodec.generateToken();
        subscription.setEmail(email);
        subscription.setStatus(SubscriptionStatus.PENDING);
        subscription.setConsentAt(LocalDateTime.now());
        subscription.setConfirmationHash(tokenCodec.hash(confirmationToken));
        subscription.setConfirmationExpiresAt(LocalDateTime.now().plusHours(24));
        subscription.setUnsubscribeHash(null);
        repository.save(subscription);
        mailService.sendConfirmation(email, confirmationToken);
    }

    @Transactional
    public void confirm(String token) {
        NewsletterSubscription subscription = repository.findByConfirmationHash(tokenCodec.hash(token))
                .orElseThrow(() -> invalidToken("确认链接无效或已使用"));
        if (subscription.getStatus() != SubscriptionStatus.PENDING
                || subscription.getConfirmationExpiresAt() == null
                || subscription.getConfirmationExpiresAt().isBefore(LocalDateTime.now())) {
            throw invalidToken("确认链接无效或已过期");
        }
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setConfirmedAt(LocalDateTime.now());
        subscription.setConfirmationHash(null);
        subscription.setConfirmationExpiresAt(null);
    }

    @Transactional
    public void unsubscribe(String token) {
        String tokenHash = tokenCodec.hash(token);
        var issuedToken = unsubscribeTokenRepository.findForUpdate(tokenHash);
        if (issuedToken.isPresent()) {
            unsubscribe(issuedToken.get().getSubscription());
            return;
        }
        NewsletterSubscription subscription = repository.findByUnsubscribeHash(tokenHash)
                .orElseThrow(() -> invalidToken("退订链接无效或已使用"));
        unsubscribe(subscription);
    }

    private void unsubscribe(NewsletterSubscription subscription) {
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE) {
            throw invalidToken("退订链接无效或已使用");
        }
        subscription.setStatus(SubscriptionStatus.UNSUBSCRIBED);
        subscription.setUnsubscribedAt(LocalDateTime.now());
        subscription.setUnsubscribeHash(null);
        unsubscribeTokenRepository.deleteBySubscriptionId(subscription.getId());
    }

    private ApiException invalidToken(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}
