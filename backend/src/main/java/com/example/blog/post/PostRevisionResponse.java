package com.example.blog.post;

import java.time.LocalDateTime;

public record PostRevisionResponse(
        Long id,
        Long postId,
        String editorName,
        String title,
        PostStatus status,
        LocalDateTime createdAt
) {
    public static PostRevisionResponse from(PostRevision revision) {
        return new PostRevisionResponse(
                revision.getId(), revision.getPost().getId(),
                revision.getEditor() == null ? "已删除用户" : revision.getEditor().getDisplayName(),
                revision.getTitle(), revision.getStatus(), revision.getCreatedAt()
        );
    }
}
