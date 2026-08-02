package com.example.blog.post;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/posts/{key}")
public class PostInteractionController {
    private final AuthService authService;
    private final PostInteractionService interactionService;

    public PostInteractionController(AuthService authService, PostInteractionService interactionService) {
        this.authService = authService;
        this.interactionService = interactionService;
    }

    @GetMapping("/engagement")
    public PostEngagementResponse engagement(HttpServletRequest request, @PathVariable String key) {
        Long userId = authService.optionalUser(request).map(AuthenticatedUser::id).orElse(null);
        return interactionService.engagement(key, userId);
    }

    @PostMapping("/like")
    public PostEngagementResponse like(HttpServletRequest request, @PathVariable String key) {
        return interactionService.like(key, authService.requireUser(request).id());
    }

    @DeleteMapping("/like")
    public PostEngagementResponse unlike(HttpServletRequest request, @PathVariable String key) {
        return interactionService.unlike(key, authService.requireUser(request).id());
    }

    @PostMapping("/bookmark")
    public PostEngagementResponse bookmark(HttpServletRequest request, @PathVariable String key) {
        return interactionService.bookmark(key, authService.requireUser(request).id());
    }

    @DeleteMapping("/bookmark")
    public PostEngagementResponse removeBookmark(HttpServletRequest request, @PathVariable String key) {
        return interactionService.removeBookmark(key, authService.requireUser(request).id());
    }
}
