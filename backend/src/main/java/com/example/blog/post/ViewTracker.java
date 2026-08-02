package com.example.blog.post;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ViewTracker {
    private static final int MAX_ENTRIES = 100_000;
    private static final Duration WINDOW = Duration.ofHours(6);
    private final ConcurrentHashMap<String, Instant> views = new ConcurrentHashMap<>();
    private final AtomicInteger trackedEntries = new AtomicInteger();
    private final int maxEntries;
    private final Duration window;
    private final Supplier<Instant> now;

    public ViewTracker() {
        this(MAX_ENTRIES, WINDOW, Instant::now);
    }

    ViewTracker(int maxEntries, Duration window, Supplier<Instant> now) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be positive");
        }
        this.maxEntries = maxEntries;
        this.window = window;
        this.now = now;
    }

    public boolean shouldCount(Long postId, String address, String userAgent) {
        String key = digest(postId + "|" + address + "|" + (userAgent == null ? "" : userAgent));
        Instant currentTime = now.get();
        while (true) {
            Instant previous = views.get(key);
            if (previous != null) {
                if (!previous.plus(window).isBefore(currentTime)) {
                    return false;
                }
                if (views.replace(key, previous, currentTime)) {
                    return true;
                }
                continue;
            }

            if (!reserveSlot(currentTime)) {
                return false;
            }
            previous = views.putIfAbsent(key, currentTime);
            if (previous == null) {
                return true;
            }
            trackedEntries.decrementAndGet();
        }
    }

    private boolean reserveSlot(Instant currentTime) {
        if (trackedEntries.get() >= maxEntries) {
            cleanup(currentTime);
        }
        while (true) {
            int current = trackedEntries.get();
            if (current >= maxEntries) {
                return false;
            }
            if (trackedEntries.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    @Scheduled(fixedDelay = 1_800_000)
    public void cleanup() {
        cleanup(now.get());
    }

    private void cleanup(Instant currentTime) {
        Instant cutoff = currentTime.minus(window);
        for (var entry : views.entrySet()) {
            if (entry.getValue().isBefore(cutoff) && views.remove(entry.getKey(), entry.getValue())) {
                trackedEntries.decrementAndGet();
            }
        }
    }

    int trackedEntries() {
        return trackedEntries.get();
    }

    private String digest(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
