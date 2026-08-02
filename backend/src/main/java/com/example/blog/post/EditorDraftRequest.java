package com.example.blog.post;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;

public record EditorDraftRequest(@NotNull JsonNode payload) {
}
