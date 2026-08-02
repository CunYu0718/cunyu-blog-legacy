package com.example.blog.auth;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrationRequest(
        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9_]{3,40}", message = "只能包含字母、数字和下划线，长度为 3-40 位")
        String username,
        @NotBlank @Size(max = 60) String displayName,
        @NotBlank @Email @Size(max = 120) String email,
        @Size(max = 6) String emailCode,
        @NotBlank @Size(min = 10, max = 80) String password,
        @Size(max = 200) String website,
        @AssertTrue(message = "必须同意隐私说明") boolean acceptedTerms
) {
}
