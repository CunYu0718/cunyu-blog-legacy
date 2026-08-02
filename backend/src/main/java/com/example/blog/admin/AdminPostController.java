package com.example.blog.admin;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.post.Post;
import com.example.blog.post.PostRequest;
import com.example.blog.post.PostService;
import com.example.blog.post.PostStatus;
import com.example.blog.post.PostRevisionService;
import com.example.blog.common.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.function.Function;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/posts")
public class AdminPostController {
    private final AuthService authService;
    private final PostService postService;
    private final PostRevisionService revisionService;
    private final AuditService auditService;

    public AdminPostController(
            AuthService authService,
            PostService postService,
            PostRevisionService revisionService,
            AuditService auditService
    ) {
        this.authService = authService;
        this.postService = postService;
        this.revisionService = revisionService;
        this.auditService = auditService;
    }

    @GetMapping
    public PageResponse<Post> list(
            HttpServletRequest request,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) PostStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        authService.requireEditor(request);
        return PageResponse.from(postService.findAdminPosts(q, category, status, page, size), Function.identity());
    }

    @GetMapping("/{id}")
    public Post detail(HttpServletRequest request, @PathVariable Long id) {
        authService.requireEditor(request);
        return postService.findAdminById(id);
    }

    @PostMapping
    public ResponseEntity<Post> create(HttpServletRequest servletRequest, @Valid @RequestBody PostRequest request) {
        AuthenticatedUser user = authService.requireEditor(servletRequest);
        Post post = postService.create(request);
        auditService.record(user, servletRequest, "CREATE", "POST", post.getId(), post.getTitle());
        return ResponseEntity.created(URI.create("/api/admin/posts/" + post.getId())).body(post);
    }

    @PutMapping("/{id}")
    public Post update(
            HttpServletRequest servletRequest,
            @PathVariable Long id,
            @Valid @RequestBody PostRequest request
    ) {
        AuthenticatedUser user = authService.requireEditor(servletRequest);
        revisionService.capture(postService.findAdminById(id), user.id());
        Post post = postService.update(id, request);
        auditService.record(user, servletRequest, "UPDATE", "POST", id, post.getTitle());
        return post;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> trash(HttpServletRequest request, @PathVariable Long id) {
        AuthenticatedUser user = authService.requireEditor(request);
        Post post = postService.findAdminById(id);
        revisionService.capture(post, user.id());
        postService.trash(id);
        auditService.record(user, request, "TRASH", "POST", id, post.getTitle());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    public Post restore(HttpServletRequest request, @PathVariable Long id) {
        AuthenticatedUser user = authService.requireEditor(request);
        Post post = postService.restore(id);
        auditService.record(user, request, "RESTORE", "POST", id, post.getTitle());
        return post;
    }

    @DeleteMapping("/{id}/purge")
    public ResponseEntity<Void> purge(HttpServletRequest request, @PathVariable Long id) {
        AuthenticatedUser user = authService.requireEditor(request);
        String title = postService.findAdminById(id).getTitle();
        postService.purge(id);
        auditService.record(user, request, "PURGE", "POST", id, title);
        return ResponseEntity.noContent().build();
    }
}
