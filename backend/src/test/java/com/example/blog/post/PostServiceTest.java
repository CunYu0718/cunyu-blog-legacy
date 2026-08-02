package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.blog.comment.CommentRepository;
import com.example.blog.admin.AnalyticsService;
import com.example.blog.common.ApiException;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {
    @Mock
    private PostRepository postRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private PostTagRepository tagRepository;

    @Mock
    private AnalyticsService analyticsService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private ViewTracker viewTracker;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private PostService postService;

    @Test
    void publicMetadataUsesDatabaseProjectionsInsteadOfLoadingPostEntities() {
        PostRepository.PublicPostAggregate aggregate = mock(PostRepository.PublicPostAggregate.class);
        when(postRepository.findPublicCategories(any(LocalDateTime.class)))
                .thenReturn(List.of("Notes", "技术"));
        when(postRepository.findPublicTags(any(LocalDateTime.class)))
                .thenReturn(List.of("Spring Boot", "Vue"));
        when(postRepository.aggregatePublicPosts(any(LocalDateTime.class))).thenReturn(aggregate);
        when(aggregate.getPosts()).thenReturn(12L);
        when(aggregate.getCategories()).thenReturn(2L);
        when(aggregate.getTotalReads()).thenReturn(2048L);
        when(postRepository.countPublicTags(any(LocalDateTime.class))).thenReturn(2L);

        assertThat(postService.findCategories()).containsExactly("Notes", "技术");
        assertThat(postService.findTags()).containsExactly("Spring Boot", "Vue");
        assertThat(postService.publicStats()).isEqualTo(new PublicPostStatsResponse(12, 2, 2, 2048));

        verify(postRepository, never()).findAll(any(Specification.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void publicArchiveUsesBoundedMonthlyProjectionAndPeriodQuery() {
        PostRepository.ArchivePeriodCount period = mock(PostRepository.ArchivePeriodCount.class);
        when(period.getYear()).thenReturn(2026);
        when(period.getMonth()).thenReturn(8);
        when(period.getPostCount()).thenReturn(4L);
        when(postRepository.findPublicArchivePeriods(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(period));
        when(postRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        assertThat(postService.findArchivePeriods()).containsExactly(new PostArchivePeriod(2026, 8, 4));
        assertThat(postService.findPublishedByPeriod(2026, 8, -1, 500)).isEmpty();
        assertThatThrownBy(() -> postService.findPublishedByPeriod(2026, 13, 0, 10))
                .isInstanceOf(ApiException.class)
                .hasMessage("归档年月无效");

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findPublicArchivePeriods(any(LocalDateTime.class), pageable.capture());
        verify(postRepository).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getAllValues().get(0).getPageSize()).isEqualTo(240);
        assertThat(pageable.getAllValues().get(1).getPageNumber()).isZero();
        assertThat(pageable.getAllValues().get(1).getPageSize()).isEqualTo(50);
    }

    @Test
    void adminTaxonomyUsesGroupedDatabaseProjections() {
        PostRepository.TaxonomyCount category = mock(PostRepository.TaxonomyCount.class);
        PostRepository.TaxonomyCount tag = mock(PostRepository.TaxonomyCount.class);
        when(category.getName()).thenReturn("技术");
        when(category.getPostCount()).thenReturn(7L);
        when(tag.getName()).thenReturn("Java");
        when(tag.getPostCount()).thenReturn(4L);
        when(postRepository.findAdminCategoryCounts()).thenReturn(List.of(category));
        when(postRepository.findAdminTagCounts()).thenReturn(List.of(tag));

        assertThat(postService.taxonomy()).isEqualTo(new TaxonomyOverview(
                List.of(new TaxonomyItem("技术", 7)),
                List.of(new TaxonomyItem("Java", 4))
        ));

        verify(postRepository, never()).findAll();
    }

    @Test
    void taxonomyMutationsOnlyLoadAffectedPosts() {
        Post categoryPost = post("Category", PostStatus.PUBLISHED, null);
        categoryPost.setCategory("旧分类");
        ReflectionTestUtils.setField(categoryPost, "id", 11L);
        Post tagPost = post("Tag", PostStatus.PUBLISHED, null);
        tagPost.setTags("Java, Vue");
        ReflectionTestUtils.setField(tagPost, "id", 12L);
        when(postRepository.findActiveByTaxonomyCategoryAfterId(
                eq("旧分类"), eq(0L), any(Pageable.class)
        )).thenReturn(List.of(categoryPost));
        when(postRepository.findActiveByNormalizedTagAfterId(
                eq("java"), eq(0L), any(Pageable.class)
        )).thenReturn(List.of(tagPost));
        when(postRepository.findAdminCategoryCounts()).thenReturn(List.of());
        when(postRepository.findAdminTagCounts()).thenReturn(List.of());
        when(tagRepository.save(any(PostTag.class))).thenAnswer(invocation -> invocation.getArgument(0));

        postService.renameCategory("旧分类", "新分类");
        postService.renameTag("Java", "Kotlin");

        assertThat(categoryPost.getCategory()).isEqualTo("新分类");
        assertThat(tagPost.getTags()).isEqualTo("Kotlin, Vue");
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findActiveByTaxonomyCategoryAfterId(
                eq("旧分类"), eq(0L), pageable.capture()
        );
        verify(postRepository).findActiveByNormalizedTagAfterId(
                eq("java"), eq(0L), pageable.capture()
        );
        assertThat(pageable.getAllValues()).allSatisfy(value -> {
            assertThat(value.getPageNumber()).isZero();
            assertThat(value.getPageSize()).isEqualTo(500);
        });
        verify(entityManager, times(2)).flush();
        verify(entityManager, times(2)).clear();
        verify(postRepository, never()).findAll();
    }

    @Test
    void discoveryFeedsUseLightweightQueriesAndBoundRssAtTheDatabase() {
        PostRepository.PublicPostAggregate aggregate = mock(PostRepository.PublicPostAggregate.class);
        SitemapPostEntry sitemapEntry = new SitemapPostEntry("sitemap-entry", LocalDateTime.now());
        RssPostEntry rssEntry = new RssPostEntry(
                "rss-entry", "RSS title", "RSS summary", LocalDateTime.now(), LocalDateTime.now()
        );
        when(postRepository.aggregatePublicPosts(any(LocalDateTime.class))).thenReturn(aggregate);
        when(aggregate.getPosts()).thenReturn(100_001L);
        when(aggregate.getCategories()).thenReturn(50_001L);
        when(postRepository.countPublicTags(any(LocalDateTime.class))).thenReturn(3L);
        when(postRepository.countPublicAuthors(any(LocalDateTime.class))).thenReturn(2L);
        when(postRepository.findSitemapEntries(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(sitemapEntry));
        when(postRepository.findPublicCategorySitemapPage(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of("技术"));
        when(postRepository.findPublicTagSitemapPage(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of("Java"));
        when(postRepository.findRssEntries(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(rssEntry));

        assertThat(postService.sitemapCounts()).isEqualTo(new SitemapCounts(100_001, 50_001, 3, 2));
        assertThat(postService.findSitemapEntries(-1, 100_000)).containsExactly(sitemapEntry);
        assertThat(postService.findSitemapCategories(-1, 100_000)).containsExactly("技术");
        assertThat(postService.findSitemapTags(-1, 100_000)).containsExactly("Java");
        assertThat(postService.findSitemapEntries(999_999, 50_000)).isEmpty();
        assertThat(postService.findRssEntries()).containsExactly(rssEntry);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findSitemapEntries(any(LocalDateTime.class), pageable.capture());
        verify(postRepository).findPublicCategorySitemapPage(any(LocalDateTime.class), pageable.capture());
        verify(postRepository).findPublicTagSitemapPage(any(LocalDateTime.class), pageable.capture());
        assertThat(pageable.getAllValues()).allSatisfy(value -> {
            assertThat(value.getPageNumber()).isZero();
            assertThat(value.getPageSize()).isEqualTo(50_000);
        });
        ArgumentCaptor<Pageable> rssPageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findRssEntries(any(LocalDateTime.class), rssPageable.capture());
        assertThat(rssPageable.getValue().getPageNumber()).isZero();
        assertThat(rssPageable.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void seoArchiveLookupUsesOneBoundedCanonicalNameQuery() {
        when(postRepository.findPublicCategoryNames(
                eq("技术"), any(LocalDateTime.class), any(Pageable.class)
        )).thenReturn(List.of("技术"));
        when(postRepository.findPublicTagNames(
                eq("java"), any(LocalDateTime.class), any(Pageable.class)
        )).thenReturn(List.of("Java"));

        assertThat(postService.findPublicCategoryName(" 技术 ")).isEqualTo("技术");
        assertThat(postService.findPublicTagName("JAVA")).isEqualTo("Java");
        assertThat(postService.findPublicCategoryName("x".repeat(41))).isNull();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findPublicCategoryNames(
                eq("技术"), any(LocalDateTime.class), pageable.capture()
        );
        verify(postRepository).findPublicTagNames(
                eq("java"), any(LocalDateTime.class), pageable.capture()
        );
        assertThat(pageable.getAllValues()).allSatisfy(value -> {
            assertThat(value.getPageNumber()).isZero();
            assertThat(value.getPageSize()).isEqualTo(1);
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void publicAndAdminPostPagesUseStableBoundedOrdering() {
        when(postRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        postService.findPublished(null, null, null, -1, 500);
        postService.findAdminPosts(null, null, null, -1, 500);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository, times(2)).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getAllValues()).allSatisfy(value -> {
            assertThat(value.getPageNumber()).isZero();
            assertThat(value.getPageSize()).isEqualTo(50);
        });
        assertThat(pageable.getAllValues().get(0).getSort())
                .extracting(order -> order.getProperty() + ":" + order.getDirection())
                .containsExactly("publishedAt:DESC", "createdAt:DESC", "id:DESC");
        assertThat(pageable.getAllValues().get(1).getSort())
                .extracting(order -> order.getProperty() + ":" + order.getDirection())
                .containsExactly("createdAt:DESC", "id:DESC");
    }

    @Test
    void scheduledPublicationProcessesOneStableBoundedBatch() {
        LocalDateTime firstSchedule = LocalDateTime.now().minusMinutes(2);
        LocalDateTime secondSchedule = LocalDateTime.now().minusMinutes(1);
        Post first = post("First due", PostStatus.SCHEDULED, firstSchedule);
        first.setSlug("first-due");
        Post second = post("Second due", PostStatus.SCHEDULED, secondSchedule);
        second.setSlug("second-due");
        when(postRepository.findByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAscIdAsc(
                any(PostStatus.class), any(LocalDateTime.class), any(Pageable.class)
        )).thenReturn(List.of(first, second));

        postService.publishDuePosts();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAscIdAsc(
                any(PostStatus.class), any(LocalDateTime.class), pageable.capture()
        );
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        assertThat(List.of(first, second)).allSatisfy(post -> {
            assertThat(post.getStatus()).isEqualTo(PostStatus.PUBLISHED);
            assertThat(post.getScheduledAt()).isNull();
        });
        assertThat(first.getPublishedAt()).isEqualTo(firstSchedule);
        assertThat(second.getPublishedAt()).isEqualTo(secondSchedule);
        verify(eventPublisher).publishEvent(PostPublishedEvent.from(first));
        verify(eventPublisher).publishEvent(PostPublishedEvent.from(second));
    }

    @Test
    void startupMetadataRepairOnlyLoadsCandidates() {
        Post post = post("Legacy post", PostStatus.PUBLISHED, null);
        post.setTags("Java");
        post.onCreate();
        ReflectionTestUtils.setField(post, "id", 31L);
        when(postRepository.findPostsNeedingMetadataRepair(eq(0L), any(Pageable.class)))
                .thenReturn(List.of(post));
        when(tagRepository.findByNormalizedName("java")).thenReturn(Optional.empty());
        when(tagRepository.save(any(PostTag.class))).thenAnswer(invocation -> invocation.getArgument(0));

        postService.ensureSlugsAndPublishedDates();

        assertThat(post.getSlug()).isEqualTo("legacy-post");
        assertThat(post.getPublishedAt()).isEqualTo(post.getCreatedAt());
        assertThat(post.getTagEntities()).singleElement()
                .extracting(PostTag::getNormalizedName)
                .isEqualTo("java");
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findPostsNeedingMetadataRepair(eq(0L), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(500);
        verify(entityManager).flush();
        verify(entityManager).clear();
        verify(postRepository, never()).findAll();
    }

    @Test
    void oversizedPublicSearchIsRejectedBeforeRepositoryAccess() {
        assertThatThrownBy(() -> postService.findPublished("a".repeat(121), null, null, 0, 10))
                .isInstanceOf(ApiException.class)
                .hasMessage("搜索关键词不能超过 120 个字符");

        verifyNoInteractions(postRepository);
    }

    @Test
    void oversizedAdminCategoryIsRejectedBeforeRepositoryAccess() {
        assertThatThrownBy(() -> postService.findAdminPosts(null, "a".repeat(41), null, 0, 12))
                .isInstanceOf(ApiException.class)
                .hasMessage("分类不能超过 40 个字符");

        verifyNoInteractions(postRepository);
    }

    @Test
    void outOfRangeNumericKeyFallsBackToSlugLookup() {
        String numericSlug = "999999999999999999999";
        Post post = post("Numeric slug", PostStatus.PUBLISHED, null);
        when(postRepository.findBySlug(numericSlug)).thenReturn(Optional.of(post));

        assertThat(postService.findPublicByKey(numericSlug)).isSameAs(post);

        verify(postRepository, never()).findById(anyLong());
        verify(postRepository).findBySlug(numericSlug);
    }

    @Test
    void oversizedPostKeyIsRejectedBeforeRepositoryAccess() {
        assertThatThrownBy(() -> postService.findPublicByKey("a".repeat(161)))
                .isInstanceOf(PostNotFoundException.class)
                .hasMessage("文章不存在");

        verifyNoInteractions(postRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void detailResolvesPostOnceBeforeViewDeduplication() {
        Post post = post("Detail", PostStatus.PUBLISHED, null);
        post.setSlug("detail");
        post.onCreate();
        when(postRepository.findBySlug("detail")).thenReturn(Optional.of(post));
        when(postRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        when(viewTracker.shouldCount(null, "127.0.0.1", "test-agent")).thenReturn(false);

        PostDetailResponse detail = postService.findDetail("detail", true, "127.0.0.1", "test-agent");

        assertThat(detail.title()).isEqualTo("Detail");
        verify(postRepository, times(1)).findBySlug("detail");
        verify(viewTracker).shouldCount(null, "127.0.0.1", "test-agent");
        verify(postRepository, never()).incrementViewCount(any());
    }

    @Test
    void publicVisibilityRespectsPublicationState() {
        Post published = post("Published", PostStatus.PUBLISHED, null);
        Post draft = post("Draft", PostStatus.DRAFT, null);
        Post future = post("Future", PostStatus.SCHEDULED, LocalDateTime.now().plusHours(1));
        Post due = post("Due", PostStatus.SCHEDULED, LocalDateTime.now().minusMinutes(1));
        Post trashed = post("Trashed", PostStatus.TRASHED, null);
        assertThat(postService.isPubliclyVisible(published)).isTrue();
        assertThat(postService.isPubliclyVisible(draft)).isFalse();
        assertThat(postService.isPubliclyVisible(future)).isFalse();
        assertThat(postService.isPubliclyVisible(due)).isTrue();
        assertThat(postService.isPubliclyVisible(trashed)).isFalse();
    }

    @Test
    void newPostDefaultsToDraft() {
        when(postRepository.save(any(Post.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Post created = postService.create(request(null, null));

        assertThat(created.getStatus()).isEqualTo(PostStatus.DRAFT);
        assertThat(created.getScheduledAt()).isNull();
    }

    @Test
    void scheduledPostRequiresFutureDate() {
        assertThatThrownBy(() -> postService.create(
                request(PostStatus.SCHEDULED, LocalDateTime.now().minusMinutes(1))))
                .isInstanceOf(ApiException.class)
                .hasMessage("定时发布时间必须晚于当前时间");
    }

    @Test
    void postRequiresCoverEvenWhenServiceIsCalledDirectly() {
        PostRequest request = new PostRequest(
                null,
                "Title",
                "Summary",
                "Content",
                "Author",
                "Category",
                "tag",
                "  ",
                false,
                PostStatus.DRAFT,
                null
        );

        assertThatThrownBy(() -> postService.create(request))
                .isInstanceOf(ApiException.class)
                .hasMessage("请上传文章封面");
    }

    @Test
    void trashAndRestoreKeepsPostAndComments() {
        Post post = post("Draft", PostStatus.DRAFT, null);
        when(postRepository.findById(7L)).thenReturn(Optional.of(post));

        postService.trash(7L);
        assertThat(post.getStatus()).isEqualTo(PostStatus.TRASHED);

        Post restored = postService.restore(7L);
        assertThat(restored.getStatus()).isEqualTo(PostStatus.DRAFT);
    }

    @Test
    void purgeRequiresTrashAndDeletesCommentsFirst() {
        Post post = post("Trash", PostStatus.TRASHED, null);
        when(postRepository.findById(9L)).thenReturn(Optional.of(post));

        postService.purge(9L);

        verify(commentRepository).deleteByPostId(9L);
        verify(postRepository).deleteById(9L);
    }

    private Post post(String title, PostStatus status, LocalDateTime scheduledAt) {
        Post post = new Post();
        post.setTitle(title);
        post.setSummary(title + " summary");
        post.setContent(title + " content");
        post.setAuthor("Author");
        post.setCategory("Category");
        post.setStatus(status);
        post.setScheduledAt(scheduledAt);
        return post;
    }

    private PostRequest request(PostStatus status, LocalDateTime scheduledAt) {
        return new PostRequest(
                null,
                "Title",
                "Summary",
                "Content",
                "Author",
                "Category",
                "tag",
                "/images/test-cover.jpg",
                false,
                status,
                scheduledAt
        );
    }
}
