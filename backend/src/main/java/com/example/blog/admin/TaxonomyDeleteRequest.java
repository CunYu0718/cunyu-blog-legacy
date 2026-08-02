package com.example.blog.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TaxonomyDeleteRequest(
        @NotBlank @Size(max = 80) String source
) {
}
