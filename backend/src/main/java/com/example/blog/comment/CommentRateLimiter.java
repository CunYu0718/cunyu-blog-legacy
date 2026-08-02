package com.example.blog.comment;

import com.example.blog.common.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CommentRateLimiter {
    private static final int MAX_SUBMISSIONS = 4;
    private static final int MAX_ENTRIES = 20_000;
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private final ConcurrentHashMap<String, Window> submissions = new ConcurrentHashMap<>();

    public void consume(String address) {
        if (submissions.size() >= MAX_ENTRIES) {
            cleanup();
        }
        if (submissions.size() >= MAX_ENTRIES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "评论提交较多，请稍后再试");
        }
        Instant now = Instant.now();
        Window next = submissions.compute(address, (ignored, current) -> {
            if (current == null || current.startedAt().plus(WINDOW).isBefore(now)) {
                return new Window(1, now);
            }
            return new Window(current.count() + 1, current.startedAt());
        });
        if (next.count() > MAX_SUBMISSIONS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "评论提交过于频繁，请 10 分钟后再试");
        }
    }

    @Scheduled(fixedDelay = 300_000)
    public void cleanup() {
        Instant cutoff = Instant.now().minus(WINDOW);
        submissions.entrySet().removeIf(entry -> entry.getValue().startedAt().isBefore(cutoff));
    }

    private record Window(int count, Instant startedAt) {
    }
}
