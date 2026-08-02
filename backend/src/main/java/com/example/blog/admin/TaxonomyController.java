package com.example.blog.admin;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.post.PostService;
import com.example.blog.post.TaxonomyOverview;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/taxonomy")
public class TaxonomyController {
    private final AuthService authService;
    private final PostService postService;
    private final AuditService auditService;

    public TaxonomyController(AuthService authService, PostService postService, AuditService auditService) {
        this.authService = authService;
        this.postService = postService;
        this.auditService = auditService;
    }

    @GetMapping
    public TaxonomyOverview overview(HttpServletRequest request) {
        authService.requireEditor(request);
        return postService.taxonomy();
    }

    @PostMapping("/categories/rename")
    public TaxonomyOverview renameCategory(
            HttpServletRequest servletRequest,
            @Valid @RequestBody TaxonomyRenameRequest request
    ) {
        AuthenticatedUser user = authService.requireEditor(servletRequest);
        TaxonomyOverview result = postService.renameCategory(request.source(), request.target());
        auditService.record(user, servletRequest, "RENAME", "CATEGORY", request.source(), request.target());
        return result;
    }

    @PostMapping("/categories/delete")
    public TaxonomyOverview deleteCategory(
            HttpServletRequest servletRequest,
            @Valid @RequestBody CategoryDeleteRequest request
    ) {
        AuthenticatedUser user = authService.requireEditor(servletRequest);
        TaxonomyOverview result = postService.deleteCategory(request.source(), request.fallback());
        auditService.record(user, servletRequest, "DELETE", "CATEGORY", request.source(), request.fallback());
        return result;
    }

    @PostMapping("/tags/rename")
    public TaxonomyOverview renameTag(
            HttpServletRequest servletRequest,
            @Valid @RequestBody TaxonomyRenameRequest request
    ) {
        AuthenticatedUser user = authService.requireEditor(servletRequest);
        TaxonomyOverview result = postService.renameTag(request.source(), request.target());
        auditService.record(user, servletRequest, "RENAME", "TAG", request.source(), request.target());
        return result;
    }

    @PostMapping("/tags/delete")
    public TaxonomyOverview deleteTag(
            HttpServletRequest servletRequest,
            @Valid @RequestBody TaxonomyDeleteRequest request
    ) {
        AuthenticatedUser user = authService.requireEditor(servletRequest);
        TaxonomyOverview result = postService.deleteTag(request.source());
        auditService.record(user, servletRequest, "DELETE", "TAG", request.source(), null);
        return result;
    }
}
