package com.example.blog.comment;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.common.ClientAddressResolver;
import com.example.blog.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.function.Function;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/posts/{postId}/comments")
@ConditionalOnProperty(name = "blog.comments.enabled", havingValue = "true")
public class CommentController {
    private final CommentService commentService;
    private final CommentRateLimiter rateLimiter;
    private final ClientAddressResolver addressResolver;
    private final AuthService authService;

    public CommentController(
            CommentService commentService,
            CommentRateLimiter rateLimiter,
            ClientAddressResolver addressResolver,
            AuthService authService
    ) {
        this.commentService = commentService;
        this.rateLimiter = rateLimiter;
        this.addressResolver = addressResolver;
        this.authService = authService;
    }

    @GetMapping
    public PageResponse<PublicCommentResponse> list(
            @PathVariable Long postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return PageResponse.from(commentService.approvedForPost(postId, page, size), Function.identity());
    }

    @PostMapping
    public ResponseEntity<Void> create(
            HttpServletRequest servletRequest,
            @PathVariable Long postId,
            @Valid @RequestBody CommentRequest request
    ) {
        if (request.website() != null && !request.website().isBlank()) {
            return ResponseEntity.accepted().build();
        }
        rateLimiter.consume(addressResolver.resolve(servletRequest));
        AuthenticatedUser user = authService.optionalUser(servletRequest).orElse(null);
        CommentResponse comment = commentService.create(postId, request, user);
        return ResponseEntity.accepted()
                .location(URI.create("/api/posts/" + postId + "/comments/" + comment.id()))
                .build();
    }
}
