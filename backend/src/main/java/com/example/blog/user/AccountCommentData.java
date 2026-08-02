package com.example.blog.user;

import com.example.blog.comment.CommentStatus;
import java.time.LocalDateTime;

public record AccountCommentData(
        Long id,
        Long postId,
        String postTitle,
        String authorName,
        String content,
        CommentStatus status,
        boolean replyNotifications,
        LocalDateTime createdAt
) {
}
