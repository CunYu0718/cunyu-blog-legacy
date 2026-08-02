package com.example.blog.admin;

import com.example.blog.post.DailyViewProjection;
import com.example.blog.post.PostDailyStatRepository;
import com.example.blog.post.TopPostViewProjection;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
    private static final ZoneId SITE_ZONE = ZoneId.of("Asia/Shanghai");
    private final PostDailyStatRepository repository;

    public AnalyticsService(PostDailyStatRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void recordView(Long postId) {
        repository.increment(postId, LocalDate.now(SITE_ZONE));
    }

    @Transactional(readOnly = true)
    public AdminAnalyticsResponse summary() {
        LocalDate today = LocalDate.now(SITE_ZONE);
        LocalDate since = today.minusDays(29);
        Map<LocalDate, Long> values = new LinkedHashMap<>();
        for (int offset = 0; offset < 30; offset++) {
            values.put(since.plusDays(offset), 0L);
        }
        for (DailyViewProjection point : repository.trend(since)) {
            values.put(LocalDate.parse(point.getDay()), point.getViews() == null ? 0L : point.getViews());
        }
        List<AnalyticsPoint> trend = values.entrySet().stream()
                .map(entry -> new AnalyticsPoint(entry.getKey(), entry.getValue()))
                .toList();
        List<TopPostAnalytics> topPosts = repository.topPosts(since, 5).stream()
                .map(this::toTopPost)
                .toList();
        return new AdminAnalyticsResponse(
                safeSum(today.minusDays(6)),
                safeSum(since),
                trend,
                topPosts
        );
    }

    private long safeSum(LocalDate since) {
        Long value = repository.sumViewsSince(since);
        return value == null ? 0L : value;
    }

    private TopPostAnalytics toTopPost(TopPostViewProjection post) {
        return new TopPostAnalytics(post.getPostId(), post.getTitle(), post.getViews() == null ? 0L : post.getViews());
    }
}
