package com.example.blog.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

import com.example.blog.auth.SecureTokenCodec;
import com.example.blog.post.PostPublishedEvent;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NewsletterPublicationListenerTest {
    @Test
    void eachPublicationKeepsItsOwnUnsubscribeToken() {
        NewsletterSubscriptionRepository subscriptions = mock(NewsletterSubscriptionRepository.class);
        NewsletterUnsubscribeTokenRepository unsubscribeTokens = mock(NewsletterUnsubscribeTokenRepository.class);
        NewsletterMailService mailService = mock(NewsletterMailService.class);
        SecureTokenCodec tokenCodec = mock(SecureTokenCodec.class);
        EntityManager entityManager = mock(EntityManager.class);
        NewsletterSubscription subscription = new NewsletterSubscription();
        subscription.setEmail("reader@example.com");
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        when(mailService.isEnabled()).thenReturn(true);
        when(subscriptions.findActiveRecipientsAfter(
                org.mockito.ArgumentMatchers.eq(SubscriptionStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq(0L),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(List.of(new NewsletterRecipient(7L, "reader@example.com")));
        when(subscriptions.getReferenceById(7L)).thenReturn(subscription);
        when(tokenCodec.generateToken()).thenReturn("older-token", "newer-token");
        when(tokenCodec.hash("older-token")).thenReturn("older-hash");
        when(tokenCodec.hash("newer-token")).thenReturn("newer-hash");
        NewsletterPublicationListener listener = new NewsletterPublicationListener(
                subscriptions, unsubscribeTokens, mailService, tokenCodec, entityManager, 500
        );

        listener.published(new PostPublishedEvent(1L, "first", "第一篇", "摘要"));
        listener.published(new PostPublishedEvent(2L, "second", "第二篇", "摘要"));

        ArgumentCaptor<NewsletterUnsubscribeToken> captor = ArgumentCaptor.forClass(NewsletterUnsubscribeToken.class);
        verify(unsubscribeTokens, times(2)).save(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(NewsletterUnsubscribeToken::getTokenHash)
                .containsExactly("older-hash", "newer-hash");
        verify(mailService).sendPublication("reader@example.com", "older-token",
                new PostPublishedEvent(1L, "first", "第一篇", "摘要"));
        verify(mailService).sendPublication("reader@example.com", "newer-token",
                new PostPublishedEvent(2L, "second", "第二篇", "摘要"));
        verify(entityManager, times(2)).flush();
        verify(entityManager, times(2)).clear();
    }

    @Test
    void largeRecipientSetsUseBoundedKeysetBatches() {
        NewsletterSubscriptionRepository subscriptions = mock(NewsletterSubscriptionRepository.class);
        NewsletterUnsubscribeTokenRepository unsubscribeTokens = mock(NewsletterUnsubscribeTokenRepository.class);
        NewsletterMailService mailService = mock(NewsletterMailService.class);
        SecureTokenCodec tokenCodec = mock(SecureTokenCodec.class);
        EntityManager entityManager = mock(EntityManager.class);
        NewsletterSubscription reference = new NewsletterSubscription();
        AtomicInteger sequence = new AtomicInteger();
        when(mailService.isEnabled()).thenReturn(true);
        when(subscriptions.findActiveRecipientsAfter(eq(SubscriptionStatus.ACTIVE), eq(0L), any()))
                .thenReturn(List.of(
                        new NewsletterRecipient(1L, "first@example.com"),
                        new NewsletterRecipient(2L, "second@example.com")
                ));
        when(subscriptions.findActiveRecipientsAfter(eq(SubscriptionStatus.ACTIVE), eq(2L), any()))
                .thenReturn(List.of(new NewsletterRecipient(3L, "third@example.com")));
        when(subscriptions.getReferenceById(any())).thenReturn(reference);
        when(tokenCodec.generateToken()).thenAnswer(call -> "token-" + sequence.incrementAndGet());
        when(tokenCodec.hash(anyString())).thenAnswer(call -> "hash-" + call.getArgument(0));
        NewsletterPublicationListener listener = new NewsletterPublicationListener(
                subscriptions, unsubscribeTokens, mailService, tokenCodec, entityManager, 2
        );
        PostPublishedEvent post = new PostPublishedEvent(1L, "post", "文章", "摘要");

        listener.published(post);

        verify(subscriptions).findActiveRecipientsAfter(eq(SubscriptionStatus.ACTIVE), eq(0L), any());
        verify(subscriptions).findActiveRecipientsAfter(eq(SubscriptionStatus.ACTIVE), eq(2L), any());
        verify(unsubscribeTokens, times(3)).save(any(NewsletterUnsubscribeToken.class));
        verify(mailService).sendPublication("first@example.com", "token-1", post);
        verify(mailService).sendPublication("second@example.com", "token-2", post);
        verify(mailService).sendPublication("third@example.com", "token-3", post);
        verify(entityManager, times(2)).flush();
        verify(entityManager, times(2)).clear();
    }
}
