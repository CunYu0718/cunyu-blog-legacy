package com.example.blog.auth;

import com.example.blog.user.UserResponse;
import java.time.LocalDateTime;

public record AuthSession(
        String token,
        LocalDateTime expiresAt,
        UserResponse user
) {
}
