package com.example.blog.subscription;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubscribeRequest(
        @NotBlank @Email @Size(max = 120) String email,
        @AssertTrue(message = "请先同意隐私说明") boolean acceptedPrivacy,
        @Size(max = 200) String website
) {
}
