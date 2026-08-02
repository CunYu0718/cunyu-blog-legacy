package com.example.blog.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @Size(max = 60) String displayName,
        @Email @Size(max = 120) String email,
        @Size(min = 10, max = 80) String password,
        UserRole role,
        Boolean enabled
) {
}
