package com.example.blog.subscription;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubscriptionTokenRequest(@NotBlank @Size(max = 200) String token) {
}
