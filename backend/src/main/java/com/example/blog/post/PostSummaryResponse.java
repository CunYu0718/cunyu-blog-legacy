package com.example.blog.post;

import java.time.LocalDateTime;

public record PostSummaryResponse(
        Long id,
        String slug,
        String title,
        String summary,
        String author,
        String category,
        String tags,
        String coverImageUrl,
        Boolean featured,
        Integer readingMinutes,
        Long viewCount,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static PostSummaryResponse from(Post post) {
        return new PostSummaryResponse(
                post.getId(),
                post.getSlug(),
                post.getTitle(),
                post.getSummary(),
                post.getAuthor(),
                post.getCategory(),
                post.getTags(),
                post.getCoverImageUrl(),
                post.getFeatured(),
                post.getReadingMinutes(),
                post.getViewCount(),
                post.getPublishedAt(),
                post.getCreatedAt(),
                post.getUpdatedAt()
        );
    }
}
