package com.example.blog.comment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.blog.common.ApiException;
import org.junit.jupiter.api.Test;

class CommentRateLimiterTest {
    @Test
    void allowsFourCommentsThenBlocksAddress() {
        CommentRateLimiter limiter = new CommentRateLimiter();
        for (int attempt = 0; attempt < 4; attempt++) {
            assertThatCode(() -> limiter.consume("203.0.113.8")).doesNotThrowAnyException();
        }
        assertThatThrownBy(() -> limiter.consume("203.0.113.8"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("频繁");
    }
}
