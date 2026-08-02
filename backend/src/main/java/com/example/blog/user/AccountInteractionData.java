package com.example.blog.user;

import java.time.LocalDateTime;

public record AccountInteractionData(Long postId, String postTitle, LocalDateTime createdAt) {
}
