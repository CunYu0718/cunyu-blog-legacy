package com.example.blog.auth;

import jakarta.validation.constraints.Pattern;

public record TotpCodeRequest(@Pattern(regexp = "\\d{6}") String code) {
}
