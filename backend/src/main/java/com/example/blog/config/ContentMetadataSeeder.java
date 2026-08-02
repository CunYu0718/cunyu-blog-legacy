package com.example.blog.config;

import com.example.blog.post.PostService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class ContentMetadataSeeder implements CommandLineRunner {
    private final PostService postService;

    public ContentMetadataSeeder(PostService postService) {
        this.postService = postService;
    }

    @Override
    public void run(String... args) {
        postService.ensureSlugsAndPublishedDates();
    }
}
