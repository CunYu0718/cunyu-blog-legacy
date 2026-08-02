package com.example.blog.config;

import com.example.blog.post.Post;
import com.example.blog.post.PostRepository;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DataSeeder implements CommandLineRunner {
    private static final int REPAIR_BATCH_SIZE = 500;

    private final PostRepository postRepository;

    public DataSeeder(PostRepository postRepository) {
        this.postRepository = postRepository;
    }

    @Override
    public void run(String... args) {
        if (postRepository.count() > 0) {
            repairMissingDefaults();
            return;
        }

        Post welcome = new Post();
        welcome.setTitle("开始记录我的计算机学习过程");
        welcome.setSummary("把环境、问题、尝试和验证结果整理成下一次可以直接复用的经验。");
        welcome.setContent("""
                ## 欢迎来到村雨的计算机学习手记

                这里记录 Linux、编程、网络排障、服务部署和开发工具的实际学习过程。

                每篇文章尽量写清使用环境、遇到的问题、尝试过的方法和最终验证结果，让经验可以被未来的自己再次使用。
                """);
        welcome.setAuthor("村雨");
        welcome.setCategory("学习方法");
        welcome.setTags("计算机学习, 经验复盘");
        welcome.setCoverImageUrl("/images/hero-workspace.jpg");
        welcome.setFeatured(true);

        Post stack = new Post();
        stack.setTitle("Vue 与 Spring Boot");
        stack.setSummary("前后端分离让界面和接口可以独立迭代。");
        stack.setContent("""
                ## 项目结构

                前端使用 Vue 3 负责交互体验，后端使用 Spring Boot 提供 REST API。

                ```text
                frontend  -> 页面、路由、样式、API 调用
                backend   -> Controller、Service、Repository、Entity
                ```

                开发阶段通过 Vite 代理转发 API 请求，后续上线时可以由 Nginx 承担静态资源服务和反向代理。
                """);
        stack.setAuthor("Admin");
        stack.setCategory("技术");
        stack.setTags("Vue3, Spring Boot, 前后端分离");
        stack.setCoverImageUrl("/images/hero-workspace.jpg");
        stack.setFeatured(true);

        postRepository.save(welcome);
        postRepository.save(stack);
    }

    private void repairMissingDefaults() {
        while (true) {
            List<Post> posts = postRepository.findPostsMissingSeedDefaults(
                    PageRequest.of(0, REPAIR_BATCH_SIZE)
            );
            if (posts.isEmpty()) {
                return;
            }
            posts.forEach(post -> {
                if (post.getCategory() == null || post.getCategory().isBlank()) {
                    post.setCategory(post.getTitle().contains("Vue") ? "技术" : "随笔");
                }
                if (post.getTags() == null || post.getTags().isBlank()) {
                    post.setTags(post.getTitle().contains("Vue") ? "Vue3, Spring Boot" : "博客, 记录");
                }
                if (post.getFeatured() == null) {
                    post.setFeatured(true);
                }
                if (post.getCoverImageUrl() == null || post.getCoverImageUrl().isBlank()) {
                    post.setCoverImageUrl("/images/hero-workspace.jpg");
                }
            });
            postRepository.saveAll(posts);
            if (posts.size() < REPAIR_BATCH_SIZE) {
                return;
            }
        }
    }
}
