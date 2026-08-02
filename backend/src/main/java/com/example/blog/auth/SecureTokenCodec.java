package com.example.blog.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
public class SecureTokenCodec {
    private final SecureRandom secureRandom = new SecureRandom();

    public String generateToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String generateRecoveryCode() {
        byte[] bytes = new byte[5];
        secureRandom.nextBytes(bytes);
        String value = HexFormat.of().withUpperCase().formatHex(bytes);
        return value.substring(0, 5) + "-" + value.substring(5);
    }

    public String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public String normalizeRecoveryCode(String value) {
        return value == null ? "" : value.replace("-", "").replace(" ", "").toUpperCase(java.util.Locale.ROOT);
    }
}
