package com.example.blog.user;

import java.time.LocalDateTime;

public record AccountSessionData(
        Long id,
        LocalDateTime createdAt,
        LocalDateTime lastUsedAt,
        LocalDateTime expiresAt,
        String ipAddress,
        String userAgent
) {
}
