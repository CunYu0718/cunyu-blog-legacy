package com.example.blog.comment;

import java.time.LocalDateTime;

public record CommentResponse(
        Long id,
        Long postId,
        Long parentId,
        String postTitle,
        String authorName,
        String email,
        String content,
        CommentStatus status,
        boolean pinned,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt
) {
    public static CommentResponse from(Comment comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getPost().getId(),
                comment.getParent() == null ? null : comment.getParent().getId(),
                comment.getPost().getTitle(),
                comment.getAuthorName(),
                comment.getEmail(),
                comment.getContent(),
                comment.getStatus(),
                Boolean.TRUE.equals(comment.getPinned()),
                comment.getCreatedAt(),
                comment.getReviewedAt()
        );
    }
}
