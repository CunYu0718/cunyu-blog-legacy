package com.example.blog.post;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostRevisionRepository extends JpaRepository<PostRevision, Long> {
    @Query("""
            select new com.example.blog.post.UploadReference(revision.id, revision.coverImageUrl, revision.content)
            from PostRevision revision
            where revision.id > :afterId
            order by revision.id
            """)
    List<UploadReference> findUploadReferencesAfter(@Param("afterId") Long afterId, Pageable pageable);

    @Query(
            value = """
                    SELECT new com.example.blog.post.PostRevisionResponse(
                        revision.id,
                        revision.post.id,
                        COALESCE(editor.displayName, '已删除用户'),
                        revision.title,
                        revision.status,
                        revision.createdAt
                    )
                    FROM PostRevision revision
                    LEFT JOIN revision.editor editor
                    WHERE revision.post.id = :postId
                    ORDER BY revision.createdAt DESC, revision.id DESC
                    """,
            countQuery = "SELECT COUNT(revision) FROM PostRevision revision WHERE revision.post.id = :postId"
    )
    Page<PostRevisionResponse> findSummariesByPostId(@Param("postId") Long postId, Pageable pageable);

    void deleteByPostId(Long postId);
}
