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
public class AccountActionRateLimiter {
    private static final int MAX_REQUESTS = 5;
    private static final int MAX_ENTRIES = 20_000;
    private static final Duration WINDOW = Duration.ofMinutes(30);
    private final ConcurrentHashMap<String, Window> requests = new ConcurrentHashMap<>();

    public void consume(String address, String subject) {
        if (requests.size() >= MAX_ENTRIES) {
            cleanup();
        }
        if (requests.size() >= MAX_ENTRIES) {
            throw tooMany();
        }
        String key = address + "|" + (subject == null ? "" : subject.trim().toLowerCase(Locale.ROOT));
        Instant now = Instant.now();
        Window next = requests.compute(key, (ignored, current) -> {
            if (current == null || current.startedAt().plus(WINDOW).isBefore(now)) {
                return new Window(1, now);
            }
            return new Window(current.count() + 1, current.startedAt());
        });
        if (next.count() > MAX_REQUESTS) {
            throw tooMany();
        }
    }

    @Scheduled(fixedDelay = 600_000)
    public void cleanup() {
        Instant cutoff = Instant.now().minus(WINDOW);
        requests.entrySet().removeIf(entry -> entry.getValue().startedAt().isBefore(cutoff));
    }

    private ApiException tooMany() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");
    }

    private record Window(int count, Instant startedAt) {
    }
}
