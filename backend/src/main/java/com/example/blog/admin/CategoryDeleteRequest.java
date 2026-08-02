package com.example.blog.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryDeleteRequest(
        @NotBlank @Size(max = 80) String source,
        @Size(max = 40) String fallback
) {
}
