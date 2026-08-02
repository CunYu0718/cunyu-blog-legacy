package com.example.blog.post;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record PostRequest(
        @Size(max = 160) String slug,
        @NotBlank @Size(max = 120) String title,
        @NotBlank @Size(max = 240) String summary,
        @NotBlank String content,
        @NotBlank @Size(max = 40) String author,
        @Size(max = 40) String category,
        @Size(max = 200) String tags,
        @NotBlank(message = "请上传文章封面") @Size(max = 500) String coverImageUrl,
        Boolean featured,
        PostStatus status,
        LocalDateTime scheduledAt
) {
}
