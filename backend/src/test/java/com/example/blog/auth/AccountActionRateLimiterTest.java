package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.blog.common.ApiException;
import org.junit.jupiter.api.Test;

class AccountActionRateLimiterTest {
    @Test
    void limitsRepeatedRequestsForTheSameAddressAndSubject() {
        AccountActionRateLimiter limiter = new AccountActionRateLimiter();
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.consume("203.0.113.20", "reader@example.com");
        }

        assertThatThrownBy(() -> limiter.consume("203.0.113.20", "reader@example.com"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("频繁");
    }
}
