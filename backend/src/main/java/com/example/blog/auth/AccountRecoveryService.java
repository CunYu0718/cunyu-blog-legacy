package com.example.blog.auth;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserAccount;
import com.example.blog.user.UserRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountRecoveryService {
    private final AccountActionTokenRepository actionTokenRepository;
    private final AuthTokenRepository authTokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecureTokenCodec tokenCodec;
    private final AccountMailService mailService;

    public AccountRecoveryService(
            AccountActionTokenRepository actionTokenRepository,
            AuthTokenRepository authTokenRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SecureTokenCodec tokenCodec,
            AccountMailService mailService
    ) {
        this.actionTokenRepository = actionTokenRepository;
        this.authTokenRepository = authTokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenCodec = tokenCodec;
        this.mailService = mailService;
    }

    public boolean isEmailVerificationEnabled() {
        return mailService.isEnabled();
    }

    @Transactional
    public void sendVerification(Long userId) {
        if (!mailService.isEnabled()) {
            return;
        }
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "账号不存在"));
        if (user.getEmail() == null || user.getEmail().isBlank() || user.getEmailVerifiedAt() != null) {
            return;
        }
        String token = issue(user, AccountActionType.EMAIL_VERIFICATION, Duration.ofHours(24));
        mailService.sendVerification(user.getEmail(), token);
    }

    @Transactional
    public void requestVerification(String email) {
        if (!mailService.isEnabled() || email == null || email.isBlank()) {
            return;
        }
        userRepository.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
                .filter(user -> Boolean.TRUE.equals(user.getEnabled()))
                .filter(user -> user.getEmailVerifiedAt() == null)
                .ifPresent(user -> {
                    String token = issue(user, AccountActionType.EMAIL_VERIFICATION, Duration.ofHours(24));
                    mailService.sendVerification(user.getEmail(), token);
                });
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        AccountActionToken token = consume(rawToken, AccountActionType.EMAIL_VERIFICATION);
        UserAccount user = token.getUser();
        user.setEmailVerifiedAt(LocalDateTime.now());
    }

    @Transactional
    public void requestPasswordReset(String email) {
        if (!mailService.isEnabled() || email == null || email.isBlank()) {
            return;
        }
        userRepository.findByEmailIgnoreCase(email.trim().toLowerCase(Locale.ROOT))
                .filter(user -> Boolean.TRUE.equals(user.getEnabled()))
                .ifPresent(user -> {
                    String token = issue(user, AccountActionType.PASSWORD_RESET, Duration.ofMinutes(30));
                    mailService.sendPasswordReset(user.getEmail(), token);
                });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        AccountActionToken token = consume(rawToken, AccountActionType.PASSWORD_RESET);
        UserAccount user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setEmailVerifiedAt(LocalDateTime.now());
        authTokenRepository.revokeActiveTokensForUser(user.getId(), LocalDateTime.now());
    }

    @Transactional
    public void invalidate(Long userId, AccountActionType type) {
        actionTokenRepository.deleteByUserIdAndType(userId, type);
    }

    private String issue(UserAccount user, AccountActionType type, Duration lifetime) {
        actionTokenRepository.deleteByUserIdAndType(user.getId(), type);
        String rawToken = tokenCodec.generateToken();
        AccountActionToken token = new AccountActionToken();
        token.setUser(user);
        token.setType(type);
        token.setTokenHash(tokenCodec.hash(rawToken));
        token.setExpiresAt(LocalDateTime.now().plus(lifetime));
        actionTokenRepository.save(token);
        return rawToken;
    }

    private AccountActionToken consume(String rawToken, AccountActionType type) {
        if (rawToken == null || rawToken.isBlank()) {
            throw invalidToken();
        }
        AccountActionToken token = actionTokenRepository.findActiveForUpdate(tokenCodec.hash(rawToken), type)
                .orElseThrow(this::invalidToken);
        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw invalidToken();
        }
        token.consume();
        return token;
    }

    private ApiException invalidToken() {
        return new ApiException(HttpStatus.BAD_REQUEST, "链接无效或已经过期，请重新申请");
    }

    @Scheduled(cron = "0 10 3 * * *")
    @Transactional
    public void deleteExpiredTokens() {
        actionTokenRepository.deleteByExpiresAtBefore(LocalDateTime.now().minusDays(1));
    }
}
