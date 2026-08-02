package com.example.blog.comment;

import java.time.LocalDateTime;

public record PublicCommentResponse(
        Long id,
        Long parentId,
        String authorName,
        boolean registeredUser,
        boolean pinned,
        String content,
        LocalDateTime createdAt
) {
    public static PublicCommentResponse from(Comment comment) {
        return new PublicCommentResponse(
                comment.getId(),
                comment.getParent() == null ? null : comment.getParent().getId(),
                comment.getAuthorName(),
                comment.getUser() != null,
                Boolean.TRUE.equals(comment.getPinned()),
                comment.getContent(),
                comment.getCreatedAt()
        );
    }
}
