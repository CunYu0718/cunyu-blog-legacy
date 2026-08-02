package com.example.blog.post;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;

public interface EditorDraftRepository extends JpaRepository<EditorDraft, Long> {
    @Query("""
            select new com.example.blog.post.UploadReference(draft.id, null, draft.payload)
            from EditorDraft draft
            where draft.id > :afterId
            order by draft.id
            """)
    List<UploadReference> findUploadReferencesAfter(@Param("afterId") Long afterId, Pageable pageable);

    Optional<EditorDraft> findByOwnerIdAndDraftKey(Long ownerId, String draftKey);

    void deleteByOwnerIdAndDraftKey(Long ownerId, String draftKey);
}
