package com.example.blog.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record TotpDisableRequest(
        @NotBlank String password,
        @Pattern(regexp = "\\d{6}") String code
) {
}
