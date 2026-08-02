package com.example.blog.admin;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.common.PageResponse;
import com.example.blog.post.Post;
import com.example.blog.post.PostRevisionResponse;
import com.example.blog.post.PostRevisionService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.function.Function;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/posts/{postId}/revisions")
public class PostRevisionController {
    private final AuthService authService;
    private final PostRevisionService revisionService;

    public PostRevisionController(AuthService authService, PostRevisionService revisionService) {
        this.authService = authService;
        this.revisionService = revisionService;
    }

    @GetMapping
    public PageResponse<PostRevisionResponse> list(
            HttpServletRequest request,
            @PathVariable Long postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        authService.requireEditor(request);
        return PageResponse.from(revisionService.list(postId, page, size), Function.identity());
    }

    @PostMapping("/{revisionId}/restore")
    public Post restore(
            HttpServletRequest request,
            @PathVariable Long postId,
            @PathVariable Long revisionId
    ) {
        AuthenticatedUser user = authService.requireEditor(request);
        return revisionService.restore(postId, revisionId, user.id());
    }
}
