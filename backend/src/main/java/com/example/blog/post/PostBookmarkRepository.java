package com.example.blog.post;

import com.example.blog.user.AccountInteractionData;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostBookmarkRepository extends JpaRepository<PostBookmark, Long> {
    boolean existsByPostIdAndUserId(Long postId, Long userId);

    @Modifying
    @Query(value = """
            insert into post_bookmarks (post_id, user_id, created_at)
            values (:postId, :userId, now(6))
            on duplicate key update created_at = post_bookmarks.created_at
            """, nativeQuery = true)
    int insertOrKeep(@Param("postId") Long postId, @Param("userId") Long userId);

    @Modifying
    @Query("delete from PostBookmark interaction where interaction.post.id = :postId and interaction.user.id = :userId")
    int deleteForUserAndPost(@Param("postId") Long postId, @Param("userId") Long userId);

    @EntityGraph(attributePaths = "post")
    Page<PostBookmark> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    @Query("""
            select new com.example.blog.user.AccountInteractionData(
                interaction.post.id, interaction.post.title, interaction.createdAt
            )
            from PostBookmark interaction
            where interaction.user.id = :userId
            order by interaction.createdAt desc, interaction.id desc
            """)
    List<AccountInteractionData> findAccountExportByUserId(Long userId);
}
