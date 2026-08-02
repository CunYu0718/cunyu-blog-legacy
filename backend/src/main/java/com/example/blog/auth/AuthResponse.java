package com.example.blog.auth;

import com.example.blog.user.UserResponse;
import java.time.LocalDateTime;

public record AuthResponse(
        LocalDateTime expiresAt,
        UserResponse user
) {
}
