package com.example.blog.comment;

import java.util.List;
import com.example.blog.user.AccountCommentData;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    @EntityGraph(attributePaths = {"parent", "user"})
    Page<Comment> findByPostIdAndStatusOrderByPinnedDescCreatedAtAscIdAsc(
            Long postId,
            CommentStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"post", "parent"})
    Page<Comment> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"post", "parent"})
    Page<Comment> findByStatusOrderByCreatedAtDescIdDesc(CommentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "parent"})
    Page<Comment> findByPostIdOrderByCreatedAtDescIdDesc(Long postId, Pageable pageable);

    @EntityGraph(attributePaths = {"post", "parent"})
    Page<Comment> findByPostIdAndStatusOrderByCreatedAtDescIdDesc(
            Long postId,
            CommentStatus status,
            Pageable pageable
    );

    long countByStatus(CommentStatus status);

    void deleteByPostId(Long postId);

    @Modifying
    @Query("update Comment comment set comment.user = null, comment.authorName = '已注销用户', comment.email = null where comment.user.id = :userId")
    void anonymizeByUserId(Long userId);

    @Query("""
            select new com.example.blog.user.AccountCommentData(
                comment.id, post.id, post.title, comment.authorName, comment.content, comment.status,
                case when comment.replyNotifications = true then true else false end, comment.createdAt
            )
            from Comment comment join comment.post post
            where comment.user.id = :userId
            order by comment.createdAt desc, comment.id desc
            """)
    List<AccountCommentData> findAccountExportByUserId(Long userId);
}
