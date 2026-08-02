package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ViewTrackerTest {
    @Test
    void countsOnlyOnceWithinTheWindow() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-08-01T00:00:00Z"));
        ViewTracker tracker = new ViewTracker(2, Duration.ofHours(6), now::get);

        assertThat(tracker.shouldCount(1L, "203.0.113.1", "browser")).isTrue();
        assertThat(tracker.shouldCount(1L, "203.0.113.1", "browser")).isFalse();

        now.set(now.get().plus(Duration.ofHours(6)).plusSeconds(1));
        assertThat(tracker.shouldCount(1L, "203.0.113.1", "browser")).isTrue();
        assertThat(tracker.trackedEntries()).isEqualTo(1);
    }

    @Test
    void staysBoundedAndReclaimsOnlyExpiredEntries() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-08-01T00:00:00Z"));
        ViewTracker tracker = new ViewTracker(2, Duration.ofHours(6), now::get);

        assertThat(tracker.shouldCount(1L, "203.0.113.1", "browser")).isTrue();
        assertThat(tracker.shouldCount(2L, "203.0.113.2", "browser")).isTrue();
        assertThat(tracker.shouldCount(3L, "203.0.113.3", "browser")).isFalse();
        assertThat(tracker.trackedEntries()).isEqualTo(2);

        now.set(now.get().plus(Duration.ofHours(6)).plusSeconds(1));
        assertThat(tracker.shouldCount(3L, "203.0.113.3", "browser")).isTrue();
        assertThat(tracker.trackedEntries()).isEqualTo(1);
    }
}
