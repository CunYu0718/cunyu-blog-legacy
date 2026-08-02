package com.example.blog.post;

public class PostNotFoundException extends RuntimeException {
    public PostNotFoundException() {
        super("文章不存在");
    }

    public PostNotFoundException(Long id) {
        super("Post not found: " + id);
    }

    public PostNotFoundException(String key) {
        super("文章不存在：" + key);
    }
}
