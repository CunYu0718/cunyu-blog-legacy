package com.example.blog.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.blog.common.ApiException;
import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {
    @Test
    void blocksAfterFiveFailuresAndResetsAfterSuccess() {
        LoginRateLimiter limiter = new LoginRateLimiter();

        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.check("Admin", "127.0.0.1");
            limiter.failed("Admin", "127.0.0.1");
        }

        assertThatThrownBy(() -> limiter.check("Admin", "127.0.0.1"))
                .isInstanceOf(ApiException.class)
                .hasMessage("登录失败次数过多，请 15 分钟后再试");

        limiter.succeeded("Admin", "127.0.0.1");
        assertThatCode(() -> limiter.check("Admin", "127.0.0.1")).doesNotThrowAnyException();
    }
}
