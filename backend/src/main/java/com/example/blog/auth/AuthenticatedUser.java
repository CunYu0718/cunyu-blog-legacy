package com.example.blog.auth;

import com.example.blog.user.UserAccount;
import com.example.blog.user.UserRole;

public record AuthenticatedUser(
        Long id,
        String username,
        String displayName,
        UserRole role
) {
    public static AuthenticatedUser from(UserAccount user) {
        return new AuthenticatedUser(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRole()
        );
    }
}
