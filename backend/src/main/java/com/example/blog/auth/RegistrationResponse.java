package com.example.blog.auth;

import com.example.blog.user.UserResponse;
import java.time.LocalDateTime;

public record RegistrationResponse(
        boolean verificationRequired,
        LocalDateTime expiresAt,
        UserResponse user
) {
    public static RegistrationResponse from(RegistrationResult result) {
        AuthSession session = result.session();
        return new RegistrationResponse(
                result.verificationRequired(),
                session == null ? null : session.expiresAt(),
                result.user()
        );
    }
}
