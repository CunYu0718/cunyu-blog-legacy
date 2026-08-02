package com.example.blog.auth;

import com.example.blog.common.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RegistrationRateLimiter {
    private static final int MAX_REGISTRATIONS = 5;
    private static final int MAX_ENTRIES = 20_000;
    private static final Duration WINDOW = Duration.ofHours(1);
    private final ConcurrentHashMap<String, Window> registrations = new ConcurrentHashMap<>();

    public void consume(String address) {
        ensureCapacity();
        Instant now = Instant.now();
        Window next = registrations.compute(address, (ignored, current) -> {
            if (current == null || current.startedAt().plus(WINDOW).isBefore(now)) {
                return new Window(1, now);
            }
            return new Window(current.count() + 1, current.startedAt());
        });
        if (next.count() > MAX_REGISTRATIONS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "注册过于频繁，请一小时后再试");
        }
    }

    private void ensureCapacity() {
        if (registrations.size() < MAX_ENTRIES) {
            return;
        }
        cleanup();
        if (registrations.size() >= MAX_ENTRIES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "注册请求较多，请稍后再试");
        }
    }

    @Scheduled(fixedDelay = 600_000)
    public void cleanup() {
        Instant cutoff = Instant.now().minus(WINDOW);
        registrations.entrySet().removeIf(entry -> entry.getValue().startedAt().isBefore(cutoff));
    }

    int trackedAddresses() {
        return registrations.size();
    }

    private record Window(int count, Instant startedAt) {
    }
}
