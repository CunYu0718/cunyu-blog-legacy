package com.example.blog.comment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PublicCommentResponseTest {
    @Test
    void publicResponseNeverContainsEmailField() {
        assertThat(Arrays.stream(PublicCommentResponse.class.getRecordComponents())
                .map(component -> component.getName()))
                .doesNotContain("email", "status", "reviewedAt");
    }
}
