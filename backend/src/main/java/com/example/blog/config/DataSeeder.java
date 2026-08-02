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
        welcome.setTitle("第一篇博客");
        welcome.setSummary("这是项目初始化时提供的一篇示例文章。");
        welcome.setContent("""
                ## 欢迎来到你的个人博客

                这里可以记录技术笔记、生活碎片和长期思考。

                你可以从一篇短笔记开始，也可以把正在学习的主题拆成系列文章。重要的是让内容慢慢积累起来。
                """);
        welcome.setAuthor("Admin");
        welcome.setCategory("随笔");
        welcome.setTags("博客, 记录");
        welcome.setCoverImageUrl("/images/hero-anime-blue.jpg");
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
                    post.setCoverImageUrl("/images/hero-anime-blue.jpg");
                }
            });
            postRepository.saveAll(posts);
            if (posts.size() < REPAIR_BATCH_SIZE) {
                return;
            }
        }
    }
}
