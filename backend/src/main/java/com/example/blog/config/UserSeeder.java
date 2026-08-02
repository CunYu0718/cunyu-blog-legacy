package com.example.blog.config;

import com.example.blog.user.UserAccount;
import com.example.blog.user.UserRepository;
import com.example.blog.user.UserRole;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.security.SecureRandom;
import java.util.Base64;
import java.time.LocalDateTime;

@Component
public class UserSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(UserSeeder.class);
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String initialUsername;
    private final String configuredPassword;
    private final SecureRandom secureRandom = new SecureRandom();

    public UserSeeder(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${BLOG_ADMIN_USERNAME:admin}") String initialUsername,
            @Value("${BLOG_ADMIN_PASSWORD:}") String configuredPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.initialUsername = initialUsername;
        this.configuredPassword = configuredPassword;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        String initialPassword = configuredPassword.isBlank() ? generatePassword() : configuredPassword;
        UserAccount admin = new UserAccount();
        admin.setUsername(initialUsername);
        admin.setDisplayName("管理员");
        admin.setEmail("admin@example.com");
        admin.setEmailVerifiedAt(LocalDateTime.now());
        admin.setPasswordHash(passwordEncoder.encode(initialPassword));
        admin.setRole(UserRole.ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        if (configuredPassword.isBlank()) {
            log.warn("Created initial admin '{}' with one-time password '{}'; change it after login",
                    initialUsername, initialPassword);
        }
    }

    private String generatePassword() {
        byte[] bytes = new byte[18];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
