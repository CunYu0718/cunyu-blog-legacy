package com.example.blog.comment;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentRequest(
        @Size(max = 60) String authorName,
        @Email @Size(max = 120) String email,
        Boolean notifyReplies,
        @NotBlank @Size(max = 2000) String content,
        Long parentId,
        @Size(max = 200) String website
) {
}
