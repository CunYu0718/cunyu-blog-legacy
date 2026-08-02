package com.example.blog.auth;

import com.example.blog.user.UserResponse;

public record RegistrationResult(
        boolean verificationRequired,
        AuthSession session,
        UserResponse user
) {
}
