package com.example.blog.auth;

import com.example.blog.user.UserResponse;
import com.example.blog.common.ApiException;
import com.example.blog.common.ClientAddressResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final LoginRateLimiter loginRateLimiter;
    private final RegistrationRateLimiter registrationRateLimiter;
    private final AccountActionRateLimiter accountActionRateLimiter;
    private final ClientAddressResolver addressResolver;
    private final AccountRecoveryService accountRecoveryService;
    private final RegistrationEmailCodeService registrationEmailCodeService;
    private final boolean secureCookies;

    public AuthController(
            AuthService authService,
            LoginRateLimiter loginRateLimiter,
            RegistrationRateLimiter registrationRateLimiter,
            AccountActionRateLimiter accountActionRateLimiter,
            ClientAddressResolver addressResolver,
            AccountRecoveryService accountRecoveryService,
            RegistrationEmailCodeService registrationEmailCodeService,
            @Value("${blog.security.secure-cookies:false}") boolean secureCookies
    ) {
        this.authService = authService;
        this.loginRateLimiter = loginRateLimiter;
        this.registrationRateLimiter = registrationRateLimiter;
        this.accountActionRateLimiter = accountActionRateLimiter;
        this.addressResolver = addressResolver;
        this.accountRecoveryService = accountRecoveryService;
        this.registrationEmailCodeService = registrationEmailCodeService;
        this.secureCookies = secureCookies;
    }

    @PostMapping("/registration/email-code")
    public ResponseEntity<Void> sendRegistrationEmailCode(
            HttpServletRequest servletRequest,
            @Valid @RequestBody RegistrationEmailCodeRequest request
    ) {
        if (request.website() != null && !request.website().isBlank()) {
            return ResponseEntity.accepted().build();
        }
        String address = addressResolver.resolve(servletRequest);
        accountActionRateLimiter.consume(address, request.email());
        registrationEmailCodeService.sendCode(request.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(
            HttpServletRequest servletRequest,
            @Valid @RequestBody RegistrationRequest request
    ) {
        if (request.website() != null && !request.website().isBlank()) {
            return ResponseEntity.accepted().build();
        }
        String address = addressResolver.resolve(servletRequest);
        registrationRateLimiter.consume(address);
        RegistrationResult result = authService.register(
                request, address, servletRequest.getHeader("User-Agent")
        );
        ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.CREATED);
        if (result.session() != null) {
            response.header(
                    HttpHeaders.SET_COOKIE,
                    sessionCookie(result.session().token(), servletRequest, Duration.ofDays(7))
            );
        }
        return response.body(RegistrationResponse.from(result));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            HttpServletRequest servletRequest,
            @Valid @RequestBody LoginRequest request
    ) {
        String address = addressResolver.resolve(servletRequest);
        loginRateLimiter.check(request.username(), address);
        try {
            AuthSession session = authService.login(request, address, servletRequest.getHeader("User-Agent"));
            loginRateLimiter.succeeded(request.username(), address);
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, sessionCookie(session.token(), servletRequest, Duration.ofDays(7)))
                    .body(new AuthResponse(session.expiresAt(), session.user()));
        } catch (ApiException ex) {
            if (ex.getStatus() == HttpStatus.UNAUTHORIZED) {
                loginRateLimiter.failed(request.username(), address);
            }
            throw ex;
        }
    }

    @GetMapping("/me")
    public UserResponse me(HttpServletRequest request) {
        return authService.me(request);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie("", request, Duration.ZERO))
                .build();
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
            HttpServletRequest servletRequest,
            @Valid @RequestBody PasswordChangeRequest request
    ) {
        authService.changePassword(servletRequest, request);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie("", servletRequest, Duration.ZERO))
                .build();
    }

    @PostMapping("/password/forgot")
    public ResponseEntity<Void> forgotPassword(
            HttpServletRequest servletRequest,
            @Valid @RequestBody ForgotPasswordRequest request
    ) {
        if (request.website() != null && !request.website().isBlank()) {
            return ResponseEntity.accepted().build();
        }
        accountActionRateLimiter.consume(addressResolver.resolve(servletRequest), request.email());
        accountRecoveryService.requestPasswordReset(request.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/password/reset")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        accountRecoveryService.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/email/verification")
    public ResponseEntity<Void> sendEmailVerification(HttpServletRequest request) {
        AuthenticatedUser user = authService.requireUser(request);
        accountActionRateLimiter.consume(addressResolver.resolve(request), user.username());
        accountRecoveryService.sendVerification(user.id());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/email/verification/resend")
    public ResponseEntity<Void> resendEmailVerification(
            HttpServletRequest servletRequest,
            @Valid @RequestBody EmailVerificationResendRequest request
    ) {
        if (request.website() != null && !request.website().isBlank()) {
            return ResponseEntity.accepted().build();
        }
        accountActionRateLimiter.consume(addressResolver.resolve(servletRequest), request.email());
        accountRecoveryService.requestVerification(request.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/email/verify")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody EmailVerificationRequest request) {
        accountRecoveryService.verifyEmail(request.token());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions")
    public java.util.List<SessionResponse> sessions(HttpServletRequest request) {
        return authService.sessions(request);
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> revokeSession(HttpServletRequest request, @PathVariable Long id) {
        authService.revokeSession(request, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/totp/setup")
    public TotpSetupResponse setupTotp(
            HttpServletRequest request,
            @Valid @RequestBody TotpSetupRequest setupRequest
    ) {
        return authService.beginTotpSetup(request, setupRequest);
    }

    @PostMapping("/totp/enable")
    public TotpEnableResponse enableTotp(
            HttpServletRequest request,
            @Valid @RequestBody TotpCodeRequest codeRequest
    ) {
        return authService.enableTotp(request, codeRequest);
    }

    @DeleteMapping("/totp")
    public ResponseEntity<Void> disableTotp(
            HttpServletRequest request,
            @Valid @RequestBody TotpDisableRequest disableRequest
    ) {
        authService.disableTotp(request, disableRequest);
        return ResponseEntity.noContent().build();
    }

    private String sessionCookie(String token, HttpServletRequest request, Duration maxAge) {
        boolean secure = secureCookies || request.isSecure()
                || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        return ResponseCookie.from(AuthService.SESSION_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build()
                .toString();
    }

}
