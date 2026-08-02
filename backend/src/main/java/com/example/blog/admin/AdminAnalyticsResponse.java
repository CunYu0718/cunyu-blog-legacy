package com.example.blog.admin;

import java.util.List;

public record AdminAnalyticsResponse(
        long last7Days,
        long last30Days,
        List<AnalyticsPoint> trend,
        List<TopPostAnalytics> topPosts
) {
}
