package com.example.blog.auth;

import com.example.blog.common.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class LoginRateLimiter {
    private static final int MAX_FAILURES = 5;
    private static final int MAX_ADDRESS_FAILURES = 20;
    private static final int MAX_ENTRIES = 10_000;
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private final ConcurrentHashMap<String, AttemptWindow> attempts = new ConcurrentHashMap<>();

    public void check(String username, String address) {
        checkKey(accountKey(username, address), MAX_FAILURES);
        checkKey(addressKey(address), MAX_ADDRESS_FAILURES);
    }

    public void failed(String username, String address) {
        increment(accountKey(username, address));
        increment(addressKey(address));
    }

    public void succeeded(String username, String address) {
        attempts.remove(accountKey(username, address));
    }

    private void checkKey(String key, int limit) {
        AttemptWindow attempt = attempts.get(key);
        if (attempt == null) {
            return;
        }
        if (attempt.startedAt().plus(WINDOW).isBefore(Instant.now())) {
            attempts.remove(key, attempt);
            return;
        }
        if (attempt.failures() >= limit) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "登录失败次数过多，请 15 分钟后再试");
        }
    }

    private void increment(String key) {
        ensureCapacity();
        Instant now = Instant.now();
        attempts.compute(key, (ignored, current) -> {
            if (current == null || current.startedAt().plus(WINDOW).isBefore(now)) {
                return new AttemptWindow(1, now);
            }
            return new AttemptWindow(current.failures() + 1, current.startedAt());
        });
    }

    private void ensureCapacity() {
        if (attempts.size() < MAX_ENTRIES) {
            return;
        }
        cleanup();
        if (attempts.size() >= MAX_ENTRIES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "登录请求过多，请稍后再试");
        }
    }

    private String accountKey(String username, String address) {
        return "account|" + username.trim().toLowerCase(Locale.ROOT) + "|" + address;
    }

    private String addressKey(String address) {
        return "address|" + address;
    }

    @Scheduled(fixedDelay = 300_000)
    public void cleanup() {
        Instant cutoff = Instant.now().minus(WINDOW);
        attempts.entrySet().removeIf(entry -> entry.getValue().startedAt().isBefore(cutoff));
    }

    int trackedKeys() {
        return attempts.size();
    }

    private record AttemptWindow(int failures, Instant startedAt) {
    }
}
