package com.example.blog.user;

import jakarta.validation.constraints.NotBlank;

public record AccountDeleteRequest(@NotBlank String password) {
}
