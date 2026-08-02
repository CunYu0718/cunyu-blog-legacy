package com.example.blog.post;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;

public record EditorDraftResponse(String key, JsonNode payload, LocalDateTime updatedAt) {
}
