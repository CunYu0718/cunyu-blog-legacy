package com.example.blog.comment;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.admin.AuditService;
import com.example.blog.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
@RequestMapping("/api/admin/comments")
@ConditionalOnProperty(name = "blog.comments.enabled", havingValue = "true")
public class AdminCommentController {
    private final AuthService authService;
    private final CommentService commentService;
    private final AuditService auditService;

    public AdminCommentController(AuthService authService, CommentService commentService, AuditService auditService) {
        this.authService = authService;
        this.commentService = commentService;
        this.auditService = auditService;
    }

    @GetMapping
    public PageResponse<CommentResponse> list(
            HttpServletRequest request,
            @RequestParam(required = false) CommentStatus status,
            @RequestParam(required = false) Long postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        authService.requireAdmin(request);
        return PageResponse.from(commentService.findAll(status, postId, page, size), CommentResponse::from);
    }

    @PutMapping("/{id}")
    public CommentResponse review(
            HttpServletRequest servletRequest,
            @PathVariable Long id,
            @Valid @RequestBody CommentReviewRequest request
    ) {
        AuthenticatedUser user = authService.requireAdmin(servletRequest);
        CommentResponse response = commentService.review(id, request);
        auditService.record(user, servletRequest, "REVIEW_" + request.status(), "COMMENT", id, response.postTitle());
        return response;
    }

    @PostMapping("/{id}/pin")
    public CommentResponse pin(
            HttpServletRequest servletRequest,
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean value
    ) {
        AuthenticatedUser user = authService.requireAdmin(servletRequest);
        CommentResponse response = commentService.setPinned(id, value);
        auditService.record(user, servletRequest, value ? "PIN" : "UNPIN", "COMMENT", id, response.postTitle());
        return response;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            HttpServletRequest request,
            @PathVariable Long id
    ) {
        AuthenticatedUser user = authService.requireAdmin(request);
        commentService.delete(id);
        auditService.record(user, request, "DELETE", "COMMENT", id, null);
        return ResponseEntity.noContent().build();
    }
}
