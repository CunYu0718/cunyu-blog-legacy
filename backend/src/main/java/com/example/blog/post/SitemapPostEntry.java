package com.example.blog.post;

import java.time.LocalDateTime;

public record SitemapPostEntry(String slug, LocalDateTime updatedAt) {
}
