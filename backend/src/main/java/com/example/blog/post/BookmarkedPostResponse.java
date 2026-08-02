package com.example.blog.post;

import java.time.LocalDateTime;

public record BookmarkedPostResponse(
        PostSummaryResponse post,
        LocalDateTime savedAt
) {
    public static BookmarkedPostResponse from(PostBookmark bookmark) {
        return new BookmarkedPostResponse(PostSummaryResponse.from(bookmark.getPost()), bookmark.getCreatedAt());
    }
}
