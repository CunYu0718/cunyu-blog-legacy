package com.example.blog.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.blog.auth.SecureTokenCodec;
import com.example.blog.common.ApiException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SubscriptionServiceTest {
    @Test
    void subscribeStoresOnlyTokenHashAndSendsConfirmation() {
        NewsletterSubscriptionRepository repository = mock(NewsletterSubscriptionRepository.class);
        NewsletterUnsubscribeTokenRepository unsubscribeTokens = mock(NewsletterUnsubscribeTokenRepository.class);
        NewsletterMailService mailService = mock(NewsletterMailService.class);
        SecureTokenCodec tokenCodec = mock(SecureTokenCodec.class);
        when(mailService.isEnabled()).thenReturn(true);
        when(repository.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.empty());
        when(tokenCodec.generateToken()).thenReturn("raw-token");
        when(tokenCodec.hash("raw-token")).thenReturn("hashed-token");
        when(repository.save(org.mockito.ArgumentMatchers.any())).thenAnswer(call -> call.getArgument(0));

        new SubscriptionService(repository, unsubscribeTokens, mailService, tokenCodec)
                .subscribe(new SubscribeRequest("Reader@Example.com", true, ""));

        var captor = org.mockito.ArgumentCaptor.forClass(NewsletterSubscription.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("reader@example.com");
        assertThat(captor.getValue().getStatus()).isEqualTo(SubscriptionStatus.PENDING);
        assertThat(captor.getValue().getConfirmationHash()).isEqualTo("hashed-token");
        verify(mailService).sendConfirmation("reader@example.com", "raw-token");
    }

    @Test
    void disabledNewsletterDoesNotStoreUnusableSubscription() {
        NewsletterSubscriptionRepository repository = mock(NewsletterSubscriptionRepository.class);
        NewsletterMailService mailService = mock(NewsletterMailService.class);
        when(mailService.isEnabled()).thenReturn(false);

        assertThatThrownBy(() -> new SubscriptionService(
                repository, mock(NewsletterUnsubscribeTokenRepository.class), mailService, mock(SecureTokenCodec.class))
                .subscribe(new SubscribeRequest("reader@example.com", true, "")))
                .isInstanceOf(ApiException.class)
                .hasMessage("邮件订阅暂未开放，请使用 RSS");

        verifyNoInteractions(repository);
    }

    @Test
    void validConfirmationActivatesSubscriptionAndConsumesHash() {
        NewsletterSubscriptionRepository repository = mock(NewsletterSubscriptionRepository.class);
        NewsletterUnsubscribeTokenRepository unsubscribeTokens = mock(NewsletterUnsubscribeTokenRepository.class);
        NewsletterSubscription subscription = new NewsletterSubscription();
        subscription.setStatus(SubscriptionStatus.PENDING);
        subscription.setConfirmationHash("hashed-token");
        subscription.setConfirmationExpiresAt(LocalDateTime.now().plusMinutes(30));
        SecureTokenCodec tokenCodec = mock(SecureTokenCodec.class);
        when(tokenCodec.hash("raw-token")).thenReturn("hashed-token");
        when(repository.findByConfirmationHash("hashed-token")).thenReturn(Optional.of(subscription));

        new SubscriptionService(repository, unsubscribeTokens, mock(NewsletterMailService.class), tokenCodec).confirm("raw-token");

        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getConfirmationHash()).isNull();
        assertThat(subscription.getConfirmationExpiresAt()).isNull();
    }

    @Test
    void validUnsubscribeTokenStopsDeliveryAndIsConsumed() {
        NewsletterSubscriptionRepository repository = mock(NewsletterSubscriptionRepository.class);
        NewsletterUnsubscribeTokenRepository unsubscribeTokens = mock(NewsletterUnsubscribeTokenRepository.class);
        NewsletterSubscription subscription = new NewsletterSubscription();
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setUnsubscribeHash("hashed-token");
        SecureTokenCodec tokenCodec = mock(SecureTokenCodec.class);
        when(tokenCodec.hash("raw-token")).thenReturn("hashed-token");
        when(unsubscribeTokens.findForUpdate("hashed-token")).thenReturn(Optional.empty());
        when(repository.findByUnsubscribeHash("hashed-token")).thenReturn(Optional.of(subscription));

        new SubscriptionService(repository, unsubscribeTokens, mock(NewsletterMailService.class), tokenCodec).unsubscribe("raw-token");

        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.UNSUBSCRIBED);
        assertThat(subscription.getUnsubscribeHash()).isNull();
        assertThat(subscription.getUnsubscribedAt()).isNotNull();
        verify(unsubscribeTokens).deleteBySubscriptionId(subscription.getId());
    }

    @Test
    void unsubscribeLinksFromEarlierPublicationsRemainUsable() {
        NewsletterSubscriptionRepository repository = mock(NewsletterSubscriptionRepository.class);
        NewsletterUnsubscribeTokenRepository unsubscribeTokens = mock(NewsletterUnsubscribeTokenRepository.class);
        NewsletterSubscription subscription = new NewsletterSubscription();
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        NewsletterUnsubscribeToken issuedToken = NewsletterUnsubscribeToken.issue(subscription, "older-hash");
        SecureTokenCodec tokenCodec = mock(SecureTokenCodec.class);
        when(tokenCodec.hash("older-raw-token")).thenReturn("older-hash");
        when(unsubscribeTokens.findForUpdate("older-hash")).thenReturn(Optional.of(issuedToken));

        new SubscriptionService(repository, unsubscribeTokens, mock(NewsletterMailService.class), tokenCodec)
                .unsubscribe("older-raw-token");

        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.UNSUBSCRIBED);
        verify(unsubscribeTokens).deleteBySubscriptionId(subscription.getId());
    }
}
