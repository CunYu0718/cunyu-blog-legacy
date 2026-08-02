package com.example.blog.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TaxonomyRenameRequest(
        @NotBlank @Size(max = 80) String source,
        @NotBlank @Size(max = 40) String target
) {
}
