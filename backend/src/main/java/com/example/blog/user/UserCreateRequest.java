package com.example.blog.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank @Size(min = 3, max = 40) String username,
        @NotBlank @Size(max = 60) String displayName,
        @Email @Size(max = 120) String email,
        @NotBlank @Size(min = 10, max = 80) String password,
        UserRole role,
        Boolean enabled
) {
}
