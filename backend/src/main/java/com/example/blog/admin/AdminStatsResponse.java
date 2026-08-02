package com.example.blog.admin;

public record AdminStatsResponse(
        long posts,
        long publishedPosts,
        long draftPosts,
        long scheduledPosts,
        long trashedPosts,
        long categories,
        long tags,
        long featuredPosts,
        long totalReads,
        long comments,
        long pendingComments,
        long users
) {
}
