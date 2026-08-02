package com.example.blog.comment;

import jakarta.validation.constraints.NotNull;

public record CommentReviewRequest(
        @NotNull CommentStatus status
) {
}
