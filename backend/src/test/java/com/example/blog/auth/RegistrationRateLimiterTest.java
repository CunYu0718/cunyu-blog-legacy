package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.blog.common.ApiException;
import org.junit.jupiter.api.Test;

class RegistrationRateLimiterTest {
    @Test
    void limitsRegistrationsPerAddress() {
        RegistrationRateLimiter limiter = new RegistrationRateLimiter();
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.consume("203.0.113.10");
        }
        assertThatThrownBy(() -> limiter.consume("203.0.113.10"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("一小时");
    }
}
