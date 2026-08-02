package com.example.blog.post;

public record PostPublishedEvent(Long id, String slug, String title, String summary) {
    public static PostPublishedEvent from(Post post) {
        return new PostPublishedEvent(post.getId(), post.getSlug(), post.getTitle(), post.getSummary());
    }
}
