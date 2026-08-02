package com.example.blog.post;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostRepository extends JpaRepository<Post, Long>, JpaSpecificationExecutor<Post> {
    interface PublicPostAggregate {
        long getPosts();

        long getCategories();

        long getTotalReads();
    }

    interface AdminPostAggregate {
        long getPosts();

        long getPublishedPosts();

        long getDraftPosts();

        long getScheduledPosts();

        long getTrashedPosts();

        long getCategories();

        long getFeaturedPosts();

        long getTotalReads();
    }

    interface TaxonomyCount {
        String getName();

        long getPostCount();
    }

    interface ArchivePeriodCount {
        int getYear();

        int getMonth();

        long getPostCount();
    }

    List<Post> findByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAscIdAsc(
            PostStatus status,
            LocalDateTime scheduledAt,
            Pageable pageable
    );

    @Query("""
            select post from Post post
            where post.category is null or trim(post.category) = ''
               or post.tags is null or trim(post.tags) = ''
               or post.featured is null
               or post.coverImageUrl is null or trim(post.coverImageUrl) = ''
            order by post.id
            """)
    List<Post> findPostsMissingSeedDefaults(Pageable pageable);

    @Query("""
            select distinct post from Post post
            where post.id > :afterId
              and (post.slug is null or trim(post.slug) = ''
               or (post.status = com.example.blog.post.PostStatus.PUBLISHED and post.publishedAt is null)
               or (post.tags is not null and trim(post.tags) <> '' and post.tagEntities is empty)
               or ((post.tags is null or trim(post.tags) = '') and post.tagEntities is not empty))
            order by post.id
            """)
    List<Post> findPostsNeedingMetadataRepair(@Param("afterId") Long afterId, Pageable pageable);

    @Query("""
            select new com.example.blog.post.UploadReference(post.id, post.coverImageUrl, post.content)
            from Post post
            where post.id > :afterId
            order by post.id
            """)
    List<UploadReference> findUploadReferencesAfter(@Param("afterId") Long afterId, Pageable pageable);

    @Query("""
            select distinct p.category from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and p.category is not null
              and trim(p.category) <> ''
            order by p.category
            """)
    List<String> findPublicCategories(@Param("now") LocalDateTime now);

    @Query("""
            select distinct p.author from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and p.author is not null
              and trim(p.author) <> ''
              and lower(trim(p.author)) = lower(:author)
            order by p.author
            """)
    List<String> findPublicAuthorNames(
            @Param("author") String author,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    @Query("""
            select distinct p.category from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and p.category is not null
              and trim(p.category) <> ''
            order by p.category
            """)
    List<String> findPublicCategorySitemapPage(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("""
            select distinct p.category from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and p.category is not null
              and trim(p.category) <> ''
              and lower(trim(p.category)) = lower(:category)
            order by p.category
            """)
    List<String> findPublicCategoryNames(
            @Param("category") String category,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    @Query("""
            select distinct tag.name from Post p join p.tagEntities tag
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
            order by tag.name
            """)
    List<String> findPublicTags(@Param("now") LocalDateTime now);

    @Query(value = """
            select year(coalesce(published_at, created_at)) as year,
                   month(coalesce(published_at, created_at)) as month,
                   count(*) as postCount
            from posts
            where status = 'PUBLISHED' or (status = 'SCHEDULED' and scheduled_at <= :now)
            group by year(coalesce(published_at, created_at)), month(coalesce(published_at, created_at))
            order by year desc, month desc
            """, nativeQuery = true)
    List<ArchivePeriodCount> findPublicArchivePeriods(
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    @Query("""
            select distinct tag.name from Post p join p.tagEntities tag
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
            order by tag.name
            """)
    List<String> findPublicTagSitemapPage(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("""
            select distinct p.author from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and p.author is not null
              and trim(p.author) <> ''
            order by p.author
            """)
    List<String> findPublicAuthorSitemapPage(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("""
            select distinct tag.name from Post p join p.tagEntities tag
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and tag.normalizedName = :normalizedName
            order by tag.name
            """)
    List<String> findPublicTagNames(
            @Param("normalizedName") String normalizedName,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    @Query("""
            select count(p) as posts,
                   count(distinct nullif(trim(p.category), '')) as categories,
                   coalesce(sum(p.viewCount), 0) as totalReads
            from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
            """)
    PublicPostAggregate aggregatePublicPosts(@Param("now") LocalDateTime now);

    @Query("""
            select count(distinct tag.id) from Post p join p.tagEntities tag
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
            """)
    long countPublicTags(@Param("now") LocalDateTime now);

    @Query("""
            select count(distinct trim(p.author)) from Post p
            where (p.status = com.example.blog.post.PostStatus.PUBLISHED
                or (p.status = com.example.blog.post.PostStatus.SCHEDULED and p.scheduledAt <= :now))
              and p.author is not null
              and trim(p.author) <> ''
            """)
    long countPublicAuthors(@Param("now") LocalDateTime now);

    @Query(value = """
            select coalesce(sum(case when status is null or status <> 'TRASHED' then 1 else 0 end), 0) as posts,
                   coalesce(sum(case when status is null or status = 'PUBLISHED' then 1 else 0 end), 0) as publishedPosts,
                   coalesce(sum(case when status = 'DRAFT' then 1 else 0 end), 0) as draftPosts,
                   coalesce(sum(case when status = 'SCHEDULED' then 1 else 0 end), 0) as scheduledPosts,
                   coalesce(sum(case when status = 'TRASHED' then 1 else 0 end), 0) as trashedPosts,
                   count(distinct case
                       when status is null or status <> 'TRASHED'
                       then coalesce(nullif(trim(category), ''), '未分类')
                   end) as categories,
                   coalesce(sum(case when featured = 1 then 1 else 0 end), 0) as featuredPosts,
                   coalesce(sum(view_count), 0) as totalReads
            from posts
            """, nativeQuery = true)
    AdminPostAggregate aggregateAdminPosts();

    @Query("""
            select count(distinct tag.id) from Post post join post.tagEntities tag
            where post.status is null or post.status <> com.example.blog.post.PostStatus.TRASHED
            """)
    long countAdminTags();

    @Query("""
            select coalesce(nullif(trim(post.category), ''), '未分类') as name,
                   count(post) as postCount
            from Post post
            where post.status is null or post.status <> com.example.blog.post.PostStatus.TRASHED
            group by coalesce(nullif(trim(post.category), ''), '未分类')
            order by coalesce(nullif(trim(post.category), ''), '未分类')
            """)
    List<TaxonomyCount> findAdminCategoryCounts();

    @Query("""
            select tag.name as name, count(distinct post.id) as postCount
            from Post post join post.tagEntities tag
            where post.status is null or post.status <> com.example.blog.post.PostStatus.TRASHED
            group by tag.id, tag.name
            order by tag.name
            """)
    List<TaxonomyCount> findAdminTagCounts();

    @Query("""
            select post from Post post
            where post.id > :afterId
              and (post.status is null or post.status <> com.example.blog.post.PostStatus.TRASHED)
              and ((:category = '未分类' and (post.category is null or trim(post.category) = ''))
                   or lower(trim(post.category)) = lower(:category))
            order by post.id
            """)
    List<Post> findActiveByTaxonomyCategoryAfterId(
            @Param("category") String category,
            @Param("afterId") Long afterId,
            Pageable pageable
    );

    @Query("""
            select distinct post from Post post join post.tagEntities tag
            where post.id > :afterId
              and (post.status is null or post.status <> com.example.blog.post.PostStatus.TRASHED)
              and tag.normalizedName = :normalizedName
            order by post.id
            """)
    List<Post> findActiveByNormalizedTagAfterId(
            @Param("normalizedName") String normalizedName,
            @Param("afterId") Long afterId,
            Pageable pageable
    );

    @Query("""
            select new com.example.blog.post.SitemapPostEntry(post.slug, post.updatedAt)
            from Post post
            where (post.status = com.example.blog.post.PostStatus.PUBLISHED
                or (post.status = com.example.blog.post.PostStatus.SCHEDULED and post.scheduledAt <= :now))
            order by post.publishedAt desc, post.createdAt desc, post.id desc
            """)
    List<SitemapPostEntry> findSitemapEntries(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("""
            select new com.example.blog.post.RssPostEntry(
                post.slug, post.title, post.summary, post.publishedAt, post.createdAt
            )
            from Post post
            where (post.status = com.example.blog.post.PostStatus.PUBLISHED
                or (post.status = com.example.blog.post.PostStatus.SCHEDULED and post.scheduledAt <= :now))
            order by post.publishedAt desc, post.createdAt desc, post.id desc
            """)
    List<RssPostEntry> findRssEntries(@Param("now") LocalDateTime now, Pageable pageable);

    Optional<Post> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    @Modifying
    @Query("update Post post set post.viewCount = coalesce(post.viewCount, 0) + 1 where post.id = :id")
    void incrementViewCount(Long id);

    @Query(value = """
            select distinct post.* from posts post
            left join post_tags relation on relation.post_id = post.id
            left join tags tag on tag.id = relation.tag_id
            where (post.status = 'PUBLISHED' or (post.status = 'SCHEDULED' and post.scheduled_at <= :now))
              and match(post.title, post.summary, post.content, post.author) against (:searchText in natural language mode)
              and (:category = '' or lower(post.category) = :category)
              and (:tag = '' or tag.normalized_name = :tag)
            order by coalesce(post.published_at, post.created_at) desc, post.id desc
            """,
            countQuery = """
            select count(distinct post.id) from posts post
            left join post_tags relation on relation.post_id = post.id
            left join tags tag on tag.id = relation.tag_id
            where (post.status = 'PUBLISHED' or (post.status = 'SCHEDULED' and post.scheduled_at <= :now))
              and match(post.title, post.summary, post.content, post.author) against (:searchText in natural language mode)
              and (:category = '' or lower(post.category) = :category)
              and (:tag = '' or tag.normalized_name = :tag)
            """,
            nativeQuery = true)
    Page<Post> searchPublished(
            @Param("searchText") String searchText,
            @Param("category") String category,
            @Param("tag") String tag,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );
}
