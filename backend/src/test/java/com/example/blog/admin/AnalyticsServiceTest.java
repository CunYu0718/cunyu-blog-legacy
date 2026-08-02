package com.example.blog.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.blog.post.DailyViewProjection;
import com.example.blog.post.PostDailyStatRepository;
import com.example.blog.post.TopPostViewProjection;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnalyticsServiceTest {
    @Test
    void fillsMissingDaysAndMapsTopPosts() {
        PostDailyStatRepository repository = mock(PostDailyStatRepository.class);
        DailyViewProjection daily = mock(DailyViewProjection.class);
        when(daily.getDay()).thenReturn(LocalDate.now().toString());
        when(daily.getViews()).thenReturn(7L);
        TopPostViewProjection top = mock(TopPostViewProjection.class);
        when(top.getPostId()).thenReturn(3L);
        when(top.getTitle()).thenReturn("热门文章");
        when(top.getViews()).thenReturn(5L);
        when(repository.trend(any())).thenReturn(List.of(daily));
        when(repository.topPosts(any(), anyInt())).thenReturn(List.of(top));
        when(repository.sumViewsSince(any())).thenReturn(7L);

        AdminAnalyticsResponse result = new AnalyticsService(repository).summary();

        assertThat(result.trend()).hasSize(30);
        assertThat(result.trend().get(29).views()).isEqualTo(7);
        assertThat(result.topPosts()).containsExactly(new TopPostAnalytics(3L, "热门文章", 5L));
        assertThat(result.last7Days()).isEqualTo(7);
        assertThat(result.last30Days()).isEqualTo(7);
    }
}
