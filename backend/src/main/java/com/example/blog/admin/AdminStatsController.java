package com.example.blog.admin;

import com.example.blog.auth.AuthService;
import com.example.blog.comment.CommentRepository;
import com.example.blog.comment.CommentStatus;
import com.example.blog.post.PostRepository;
import com.example.blog.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/stats")
public class AdminStatsController {
    private final AuthService authService;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final UserRepository userRepository;
    private final AnalyticsService analyticsService;

    public AdminStatsController(
            AuthService authService,
            PostRepository postRepository,
            CommentRepository commentRepository,
            UserRepository userRepository,
            AnalyticsService analyticsService
    ) {
        this.authService = authService;
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.analyticsService = analyticsService;
    }

    @GetMapping
    public AdminStatsResponse stats(HttpServletRequest request) {
        authService.requireStaff(request);
        PostRepository.AdminPostAggregate posts = postRepository.aggregateAdminPosts();
        return new AdminStatsResponse(
                posts.getPosts(),
                posts.getPublishedPosts(),
                posts.getDraftPosts(),
                posts.getScheduledPosts(),
                posts.getTrashedPosts(),
                posts.getCategories(),
                postRepository.countAdminTags(),
                posts.getFeaturedPosts(),
                posts.getTotalReads(),
                commentRepository.count(),
                commentRepository.countByStatus(CommentStatus.PENDING),
                userRepository.count()
        );
    }

    @GetMapping("/analytics")
    public AdminAnalyticsResponse analytics(HttpServletRequest request) {
        authService.requireStaff(request);
        return analyticsService.summary();
    }
}
