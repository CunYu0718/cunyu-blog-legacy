package com.example.blog.post;

import java.time.LocalDateTime;

public record RssPostEntry(
        String slug,
        String title,
        String summary,
        LocalDateTime publishedAt,
        LocalDateTime createdAt
) {
}
