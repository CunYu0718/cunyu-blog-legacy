package com.example.blog.post;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostDailyStatRepository extends JpaRepository<PostDailyStat, Long> {
    @Modifying
    @Query(value = """
            INSERT INTO post_daily_stats (post_id, stat_date, views)
            VALUES (:postId, :day, 1)
            ON DUPLICATE KEY UPDATE views = views + 1
            """, nativeQuery = true)
    void increment(@Param("postId") Long postId, @Param("day") LocalDate day);

    @Query(value = """
            SELECT DATE_FORMAT(stat_date, '%Y-%m-%d') AS day, SUM(views) AS views
            FROM post_daily_stats
            WHERE stat_date >= :since
            GROUP BY stat_date
            ORDER BY stat_date
            """, nativeQuery = true)
    List<DailyViewProjection> trend(@Param("since") LocalDate since);

    @Query(value = """
            SELECT p.id AS postId, p.title AS title, SUM(s.views) AS views
            FROM post_daily_stats s
            JOIN posts p ON p.id = s.post_id
            WHERE s.stat_date >= :since
            GROUP BY p.id, p.title
            ORDER BY views DESC, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<TopPostViewProjection> topPosts(@Param("since") LocalDate since, @Param("limit") int limit);

    @Query("select coalesce(sum(stat.views), 0) from PostDailyStat stat where stat.statDate >= :since")
    Long sumViewsSince(@Param("since") LocalDate since);
}
