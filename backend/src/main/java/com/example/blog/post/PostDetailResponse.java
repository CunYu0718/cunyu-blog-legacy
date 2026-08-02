package com.example.blog.post;

import java.time.LocalDateTime;
import java.util.List;

public record PostDetailResponse(
        Long id,
        String slug,
        String title,
        String summary,
        String content,
        String author,
        String category,
        String tags,
        String coverImageUrl,
        Integer readingMinutes,
        Long viewCount,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        PostSummaryResponse previous,
        PostSummaryResponse next,
        List<PostSummaryResponse> related
) {
}
