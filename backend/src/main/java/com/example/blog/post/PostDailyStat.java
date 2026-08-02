package com.example.blog.post;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;

@Entity
@Table(name = "post_daily_stats", uniqueConstraints = @UniqueConstraint(columnNames = {"post_id", "stat_date"}))
public class PostDailyStat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "post_id", nullable = false)
    private Long postId;

    @Column(name = "stat_date", nullable = false)
    private LocalDate statDate;

    @Column(nullable = false)
    private Long views = 0L;

    public Long getId() { return id; }
    public Long getPostId() { return postId; }
    public LocalDate getStatDate() { return statDate; }
    public Long getViews() { return views; }
}
