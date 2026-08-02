package com.example.blog.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountProfileRequest(
        @NotBlank @Size(max = 60) String displayName,
        @NotBlank @Email @Size(max = 120) String email
) {
}
