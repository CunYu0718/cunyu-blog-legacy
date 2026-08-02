package com.example.blog.auth;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserAccount;
import com.example.blog.user.UserRepository;
import com.example.blog.user.UserResponse;
import com.example.blog.user.UserRole;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    public static final String SESSION_COOKIE_NAME = "blog_session";
    private static final int MAX_ACTIVE_SESSIONS = 20;
    private static final Set<UserRole> STAFF_ROLES = Set.of(UserRole.ADMIN, UserRole.EDITOR, UserRole.VIEWER);
    private final UserRepository userRepository;
    private final AuthTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpService totpService;
    private final TotpRecoveryCodeService recoveryCodeService;
    private final SecureTokenCodec tokenCodec;
    private final AccountRecoveryService accountRecoveryService;
    private final RegistrationEmailCodeService registrationEmailCodeService;

    public AuthService(
            UserRepository userRepository,
            AuthTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            TotpService totpService,
            TotpRecoveryCodeService recoveryCodeService,
            SecureTokenCodec tokenCodec,
            AccountRecoveryService accountRecoveryService,
            RegistrationEmailCodeService registrationEmailCodeService
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.totpService = totpService;
        this.recoveryCodeService = recoveryCodeService;
        this.tokenCodec = tokenCodec;
        this.accountRecoveryService = accountRecoveryService;
        this.registrationEmailCodeService = registrationEmailCodeService;
    }

    @Transactional
    public AuthSession login(LoginRequest request, String address, String userAgent) {
        UserAccount user = userRepository.findLockedByUsernameIgnoreCase(request.username().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "用户名或密码错误"));

        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "账号已禁用");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        if (accountRecoveryService.isEmailVerificationEnabled()
                && user.getRole() == UserRole.USER
                && user.getEmailVerifiedAt() == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "请先完成邮箱验证；未收到邮件时可重新发送");
        }
        if (Boolean.TRUE.equals(user.getTotpEnabled())) {
            boolean verified = totpService.verify(user.getTotpSecret(), request.otp())
                    || recoveryCodeService.consume(user.getId(), request.otp());
            if (!verified) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "请输入正确的动态验证码或恢复码");
            }
        }

        return createSession(user, address, userAgent);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public RegistrationResult register(RegistrationRequest request, String address, String userAgent) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        if (userRepository.existsByUsernameIgnoreCase(username)
                || userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "用户名或邮箱已注册");
        }
        boolean emailVerificationEnabled = accountRecoveryService.isEmailVerificationEnabled();
        if (emailVerificationEnabled) {
            registrationEmailCodeService.verifyAndConsume(email, request.emailCode());
        }

        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setDisplayName(request.displayName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(UserRole.USER);
        user.setEnabled(true);
        if (emailVerificationEnabled) {
            user.setEmailVerifiedAt(LocalDateTime.now());
        }
        user.setPrivacyAcceptedAt(LocalDateTime.now());
        user.setPrivacyVersion("2026-08-01");
        userRepository.save(user);
        AuthSession session = createSession(user, address, userAgent);
        return new RegistrationResult(false, session, session.user());
    }

    @Transactional
    public void logout(HttpServletRequest request) {
        AuthToken token = findToken(request);
        token.revoke();
    }

    @Transactional
    public void changePassword(HttpServletRequest servletRequest, PasswordChangeRequest request) {
        AuthToken token = findToken(servletRequest);
        validateActiveUser(token);
        UserAccount user = token.getUser();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "当前密码错误");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        tokenRepository.revokeActiveTokensForUser(user.getId(), LocalDateTime.now());
        accountRecoveryService.invalidate(user.getId(), AccountActionType.PASSWORD_RESET);
    }

    @Transactional
    public AuthenticatedUser requireUser(HttpServletRequest request) {
        AuthToken token = findToken(request);
        validateActiveUser(token);
        return AuthenticatedUser.from(token.getUser());
    }

    @Transactional
    public AuthenticatedUser requireStaff(HttpServletRequest request) {
        AuthenticatedUser user = requireUser(request);
        if (!STAFF_ROLES.contains(user.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "没有后台访问权限");
        }
        return user;
    }

    @Transactional
    public Optional<AuthenticatedUser> optionalUser(HttpServletRequest request) {
        String rawToken = parseTokenOrNull(request);
        if (rawToken == null) {
            return Optional.empty();
        }
        Optional<AuthToken> found = tokenRepository.findByTokenHashAndRevokedAtIsNull(hashToken(rawToken));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        AuthToken token = found.get();
        if (token.getExpiresAt().isBefore(LocalDateTime.now())
                || !Boolean.TRUE.equals(token.getUser().getEnabled())) {
            return Optional.empty();
        }
        LocalDateTime now = LocalDateTime.now();
        if (token.getLastUsedAt() == null || Duration.between(token.getLastUsedAt(), now).toMinutes() >= 5) {
            token.setLastUsedAt(now);
        }
        return Optional.of(AuthenticatedUser.from(token.getUser()));
    }

    @Transactional
    public AuthenticatedUser requireAdmin(HttpServletRequest request) {
        AuthenticatedUser user = requireUser(request);
        if (user.role() != UserRole.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "需要管理员权限");
        }
        return user;
    }

    @Transactional
    public UserResponse me(HttpServletRequest request) {
        AuthToken token = findToken(request);
        validateActiveUser(token);
        return UserResponse.from(token.getUser());
    }

    @Transactional
    public List<SessionResponse> sessions(HttpServletRequest request) {
        AuthToken current = findToken(request);
        validateActiveUser(current);
        return tokenRepository.findActiveSessionResponses(
                current.getUser().getId(), current.getId(), LocalDateTime.now()
        );
    }

    @Transactional
    public void revokeSession(HttpServletRequest request, Long sessionId) {
        AuthToken current = findToken(request);
        validateActiveUser(current);
        AuthToken target = tokenRepository.findById(sessionId)
                .filter(token -> token.getUser().getId().equals(current.getUser().getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "会话不存在"));
        target.revoke();
    }

    @Transactional
    public TotpSetupResponse beginTotpSetup(HttpServletRequest request, TotpSetupRequest setupRequest) {
        AuthToken token = findToken(request);
        validateActiveUser(token);
        UserAccount user = token.getUser();
        if (!passwordEncoder.matches(setupRequest.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "当前密码错误");
        }
        String secret = totpService.generateSecret();
        user.setTotpSecret(secret);
        user.setTotpEnabled(false);
        return new TotpSetupResponse(secret, totpService.provisioningUri(user.getUsername(), secret));
    }

    @Transactional
    public TotpEnableResponse enableTotp(HttpServletRequest request, TotpCodeRequest codeRequest) {
        AuthToken token = findToken(request);
        validateActiveUser(token);
        UserAccount user = token.getUser();
        if (!totpService.verify(user.getTotpSecret(), codeRequest.code())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "动态验证码不正确");
        }
        user.setTotpEnabled(true);
        return new TotpEnableResponse(recoveryCodeService.replaceCodes(user));
    }

    @Transactional
    public void disableTotp(HttpServletRequest request, TotpDisableRequest disableRequest) {
        AuthToken token = findToken(request);
        validateActiveUser(token);
        UserAccount user = token.getUser();
        if (!passwordEncoder.matches(disableRequest.password(), user.getPasswordHash())
                || !totpService.verify(user.getTotpSecret(), disableRequest.code())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "密码或动态验证码不正确");
        }
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        recoveryCodeService.deleteCodes(user.getId());
    }

    private AuthToken findToken(HttpServletRequest request) {
        String rawToken = parseToken(request);
        AuthToken token = tokenRepository.findByTokenHashAndRevokedAtIsNull(hashToken(rawToken))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "请先登录"));
        LocalDateTime now = LocalDateTime.now();
        if (token.getLastUsedAt() == null || Duration.between(token.getLastUsedAt(), now).toMinutes() >= 5) {
            token.setLastUsedAt(now);
        }
        return token;
    }

    private void validateActiveUser(AuthToken token) {
        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "登录已过期");
        }
        if (!Boolean.TRUE.equals(token.getUser().getEnabled())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "账号已禁用");
        }
    }

    private String parseToken(HttpServletRequest request) {
        String token = parseTokenOrNull(request);
        if (token != null) {
            return token;
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "请先登录");
    }

    private String parseTokenOrNull(HttpServletRequest request) {
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (SESSION_COOKIE_NAME.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    private AuthSession createSession(UserAccount user, String address, String userAgent) {
        UserAccount lockedUser = userRepository.findByIdForSessionUpdate(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在"));
        String token = tokenCodec.generateToken();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(7);
        AuthToken authToken = new AuthToken();
        authToken.setTokenHash(tokenCodec.hash(token));
        authToken.setUser(lockedUser);
        authToken.setExpiresAt(expiresAt);
        authToken.setIpAddress(normalize(address, 64));
        authToken.setUserAgent(normalize(userAgent, 255));
        tokenRepository.save(authToken);
        LocalDateTime now = LocalDateTime.now();
        List<Long> retainedIds = tokenRepository.findActiveSessionIds(
                lockedUser.getId(),
                now,
                PageRequest.of(0, MAX_ACTIVE_SESSIONS)
        );
        tokenRepository.revokeActiveSessionsExcept(lockedUser.getId(), retainedIds, now);
        lockedUser.setLastLoginAt(now);
        return new AuthSession(token, expiresAt, UserResponse.from(lockedUser));
    }

    private String hashToken(String token) {
        return tokenCodec.hash(token);
    }

    @Scheduled(cron = "0 20 3 * * *")
    @Transactional
    public void deleteExpiredSessions() {
        tokenRepository.deleteByExpiresAtBefore(LocalDateTime.now().minusDays(7));
    }

    private String normalize(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength);
    }
}
