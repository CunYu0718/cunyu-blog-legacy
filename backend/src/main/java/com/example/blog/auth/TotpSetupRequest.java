package com.example.blog.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TotpSetupRequest(@NotBlank @Size(max = 80) String password) {
}
