package com.example.blog.user;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.admin.AuditService;
import com.example.blog.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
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
@RequestMapping("/api/users")
public class UserController {
    private final AuthService authService;
    private final UserService userService;
    private final AuditService auditService;

    public UserController(AuthService authService, UserService userService, AuditService auditService) {
        this.authService = authService;
        this.userService = userService;
        this.auditService = auditService;
    }

    @GetMapping
    public PageResponse<UserResponse> list(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        authService.requireAdmin(request);
        return PageResponse.from(userService.findAll(page, size), Function.identity());
    }

    @PostMapping
    public UserResponse create(
            HttpServletRequest servletRequest,
            @Valid @RequestBody UserCreateRequest request
    ) {
        AuthenticatedUser currentUser = authService.requireAdmin(servletRequest);
        UserResponse created = userService.create(request);
        auditService.record(currentUser, servletRequest, "CREATE", "USER", created.id(), created.username());
        return created;
    }

    @PutMapping("/{id}")
    public UserResponse update(
            HttpServletRequest servletRequest,
            @PathVariable Long id,
            @Valid @RequestBody UserUpdateRequest request
    ) {
        AuthenticatedUser currentUser = authService.requireAdmin(servletRequest);
        UserResponse updated = userService.update(id, currentUser.id(), request);
        auditService.record(currentUser, servletRequest, "UPDATE", "USER", id, updated.username());
        return updated;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            HttpServletRequest request,
            @PathVariable Long id
    ) {
        AuthenticatedUser currentUser = authService.requireAdmin(request);
        String username = userService.findAccount(id).getUsername();
        userService.delete(id, currentUser.id());
        auditService.record(currentUser, request, "DELETE", "USER", id, username);
        return ResponseEntity.noContent().build();
    }
}
