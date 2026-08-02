package com.example.blog.user;

import com.example.blog.auth.AuthService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.common.PageResponse;
import com.example.blog.post.BookmarkedPostResponse;
import com.example.blog.post.PostInteractionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AuthService authService;
    private final UserService userService;
    private final PostInteractionService interactionService;
    private final boolean secureCookies;
    private final AccountDataExportService exportService;

    public AccountController(
            AuthService authService,
            UserService userService,
            PostInteractionService interactionService,
            @Value("${blog.security.secure-cookies:false}") boolean secureCookies,
            AccountDataExportService exportService
    ) {
        this.authService = authService;
        this.userService = userService;
        this.interactionService = interactionService;
        this.secureCookies = secureCookies;
        this.exportService = exportService;
    }

    @PutMapping("/profile")
    public UserResponse updateProfile(
            HttpServletRequest request,
            @Valid @RequestBody AccountProfileRequest profileRequest
    ) {
        AuthenticatedUser user = authService.requireUser(request);
        return userService.updateProfile(user.id(), profileRequest);
    }

    @GetMapping("/bookmarks")
    public PageResponse<BookmarkedPostResponse> bookmarks(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return interactionService.bookmarks(authService.requireUser(request).id(), page, size);
    }

    @GetMapping("/export")
    public AccountDataExport export(HttpServletRequest request) {
        return exportService.export(authService.requireUser(request).id());
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteAccount(
            HttpServletRequest request,
            @Valid @RequestBody AccountDeleteRequest deleteRequest
    ) {
        userService.deleteOwnAccount(authService.requireUser(request).id(), deleteRequest);
        boolean secure = secureCookies || request.isSecure()
                || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        String cookie = ResponseCookie.from(AuthService.SESSION_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ZERO)
                .build()
                .toString();
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie).build();
    }
}
