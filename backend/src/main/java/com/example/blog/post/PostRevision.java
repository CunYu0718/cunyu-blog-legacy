package com.example.blog.post;

import com.example.blog.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "post_revisions")
public class PostRevision {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "post_id")
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "editor_id")
    private UserAccount editor;

    @Column(nullable = false, length = 120)
    private String title;
    @Column(nullable = false, length = 240)
    private String summary;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;
    @Column(nullable = false, length = 40)
    private String author;
    @Column(length = 40)
    private String category;
    @Column(length = 200)
    private String tags;
    @Column(nullable = false, length = 500)
    private String coverImageUrl;
    @Column(nullable = false)
    private Boolean featured;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PostStatus status;
    private LocalDateTime scheduledAt;
    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public static PostRevision capture(Post post, UserAccount editor) {
        PostRevision revision = new PostRevision();
        revision.post = post;
        revision.editor = editor;
        revision.title = post.getTitle();
        revision.summary = post.getSummary();
        revision.content = post.getContent();
        revision.author = post.getAuthor();
        revision.category = post.getCategory();
        revision.tags = post.getTags();
        revision.coverImageUrl = post.getCoverImageUrl();
        revision.featured = Boolean.TRUE.equals(post.getFeatured());
        revision.status = post.getStatus();
        revision.scheduledAt = post.getScheduledAt();
        return revision;
    }

    public Long getId() { return id; }
    public Post getPost() { return post; }
    public UserAccount getEditor() { return editor; }
    public String getTitle() { return title; }
    public String getSummary() { return summary; }
    public String getContent() { return content; }
    public String getAuthor() { return author; }
    public String getCategory() { return category; }
    public String getTags() { return tags; }
    public String getCoverImageUrl() { return coverImageUrl; }
    public Boolean getFeatured() { return featured; }
    public PostStatus getStatus() { return status; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
