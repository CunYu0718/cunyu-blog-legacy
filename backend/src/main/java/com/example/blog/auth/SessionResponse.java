package com.example.blog.auth;

import java.time.LocalDateTime;

public record SessionResponse(
        Long id,
        boolean current,
        String ipAddress,
        String userAgent,
        LocalDateTime createdAt,
        LocalDateTime lastUsedAt,
        LocalDateTime expiresAt
) {
}
