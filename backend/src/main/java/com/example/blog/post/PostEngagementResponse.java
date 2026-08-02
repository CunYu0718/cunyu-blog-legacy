package com.example.blog.post;

public record PostEngagementResponse(
        long likeCount,
        boolean liked,
        boolean bookmarked
) {
}
