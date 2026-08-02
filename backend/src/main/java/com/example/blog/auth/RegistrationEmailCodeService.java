package com.example.blog.auth;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationEmailCodeService {
    private static final int MAX_ATTEMPTS = 5;
    private final RegistrationEmailCodeRepository codeRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountMailService mailService;
    private final SecureRandom secureRandom = new SecureRandom();

    public RegistrationEmailCodeService(
            RegistrationEmailCodeRepository codeRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AccountMailService mailService
    ) {
        this.codeRepository = codeRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
    }

    @Transactional
    public void sendCode(String rawEmail) {
        if (!mailService.isEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "邮箱验证码服务暂未开放");
        }
        String email = normalizeEmail(rawEmail);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }

        String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
        RegistrationEmailCode record = codeRepository.findByEmailForUpdate(email)
                .orElseGet(RegistrationEmailCode::new);
        record.setEmail(email);
        record.setCodeHash(passwordEncoder.encode(code));
        record.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        record.resetAttempts();
        record.refreshCreatedAt();
        codeRepository.save(record);
        mailService.sendRegistrationCode(email, code);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void verifyAndConsume(String rawEmail, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();
        RegistrationEmailCode record = codeRepository.findByEmailForUpdate(email)
                .orElseThrow(this::invalidCode);
        if (record.getExpiresAt().isBefore(LocalDateTime.now())
                || record.getAttempts() >= MAX_ATTEMPTS) {
            codeRepository.delete(record);
            throw invalidCode();
        }
        if (!code.matches("\\d{6}") || !passwordEncoder.matches(code, record.getCodeHash())) {
            record.recordFailedAttempt();
            if (record.getAttempts() >= MAX_ATTEMPTS) {
                record.markExpired();
            }
            throw invalidCode();
        }
        codeRepository.delete(record);
    }

    @Scheduled(cron = "0 20 3 * * *")
    @Transactional
    public void deleteExpiredCodes() {
        codeRepository.deleteByExpiresAtBefore(LocalDateTime.now().minusDays(1));
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private ApiException invalidCode() {
        return new ApiException(HttpStatus.BAD_REQUEST, "邮箱验证码错误或已过期，请重新获取");
    }
}
