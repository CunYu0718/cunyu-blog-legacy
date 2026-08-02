package com.example.blog.post;

import com.example.blog.comment.CommentRepository;
import com.example.blog.admin.AnalyticsService;
import com.example.blog.common.ApiException;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.JoinType;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.function.Consumer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostService {
    private static final int MAX_SEARCH_QUERY_LENGTH = 120;
    private static final int MAX_TAXONOMY_FILTER_LENGTH = 40;
    private static final int MAX_POST_KEY_LENGTH = 160;
    private static final int MAINTENANCE_BATCH_SIZE = 500;
    private static final int SCHEDULED_PUBLICATION_BATCH_SIZE = 100;
    private static final Sort PUBLICATION_DESC = Sort.by(
            Sort.Order.desc("publishedAt"),
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id")
    );
    private static final Sort PUBLICATION_ASC = Sort.by(
            Sort.Order.asc("publishedAt"),
            Sort.Order.asc("createdAt"),
            Sort.Order.asc("id")
    );
    private static final Sort CREATED_DESC = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("id")
    );

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final PostTagRepository tagRepository;
    private final AnalyticsService analyticsService;
    private final ApplicationEventPublisher eventPublisher;
    private final ViewTracker viewTracker;

    private final EntityManager entityManager;

    public PostService(
            PostRepository postRepository,
            CommentRepository commentRepository,
            PostTagRepository tagRepository,
            AnalyticsService analyticsService,
            ApplicationEventPublisher eventPublisher,
            ViewTracker viewTracker,
            EntityManager entityManager
    ) {
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
        this.tagRepository = tagRepository;
        this.analyticsService = analyticsService;
        this.eventPublisher = eventPublisher;
        this.viewTracker = viewTracker;
        this.entityManager = entityManager;
    }

    public Page<Post> findPublished(String query, String category, String tag, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        String normalizedQuery = normalizeFilter(query, MAX_SEARCH_QUERY_LENGTH, "搜索关键词");
        String normalizedCategory = normalizeFilter(category, MAX_TAXONOMY_FILTER_LENGTH, "分类");
        String normalizedTag = normalizeFilter(tag, MAX_TAXONOMY_FILTER_LENGTH, "标签");
        if (normalizedQuery.length() >= 2) {
            return postRepository.searchPublished(
                    normalizedQuery,
                    normalizedCategory.toLowerCase(Locale.ROOT),
                    normalizeTagKey(normalizedTag),
                    LocalDateTime.now(),
                    PageRequest.of(safePage, safeSize)
            );
        }
        Pageable pageable = PageRequest.of(safePage, safeSize, PUBLICATION_DESC);
        return postRepository.findAll(publicSpecification(normalizedQuery, normalizedCategory, normalizedTag), pageable);
    }

    public List<Post> findFeatured() {
        Specification<Post> featured = publicSpecification(null, null, null)
                .and((root, query, cb) -> cb.isTrue(root.get("featured")));
        return postRepository.findAll(featured, PageRequest.of(
                0,
                3,
                PUBLICATION_DESC
        )).getContent();
    }

    public List<String> findCategories() {
        return postRepository.findPublicCategories(LocalDateTime.now());
    }

    public List<String> findTags() {
        return postRepository.findPublicTags(LocalDateTime.now());
    }

    public List<PostArchivePeriod> findArchivePeriods() {
        return postRepository.findPublicArchivePeriods(LocalDateTime.now(), PageRequest.of(0, 240)).stream()
                .map(period -> new PostArchivePeriod(period.getYear(), period.getMonth(), period.getPostCount()))
                .toList();
    }

    public Page<Post> findPublishedByPeriod(int year, int month, int page, int size) {
        if (year < 2000 || year > 9999 || month < 1 || month > 12) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "归档年月无效");
        }
        YearMonth period = YearMonth.of(year, month);
        LocalDateTime start = period.atDay(1).atStartOfDay();
        LocalDateTime end = period.plusMonths(1).atDay(1).atStartOfDay();
        Specification<Post> specification = publicSpecification(null, null, null)
                .and((root, query, cb) -> cb.and(
                        cb.greaterThanOrEqualTo(publicationExpression(root, cb), start),
                        cb.lessThan(publicationExpression(root, cb), end)
                ));
        return postRepository.findAll(
                specification,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), PUBLICATION_DESC)
        );
    }

    public String findPublicCategoryName(String category) {
        String normalized = normalizeText(category, "");
        if (normalized.isBlank() || normalized.length() > MAX_TAXONOMY_FILTER_LENGTH) {
            return null;
        }
        return postRepository.findPublicCategoryNames(
                normalized,
                LocalDateTime.now(),
                PageRequest.of(0, 1)
        ).stream().findFirst().orElse(null);
    }

    public String findPublicTagName(String tag) {
        String normalized = normalizeText(tag, "");
        if (normalized.isBlank() || normalized.length() > MAX_TAXONOMY_FILTER_LENGTH) {
            return null;
        }
        return postRepository.findPublicTagNames(
                normalizeTagKey(normalized),
                LocalDateTime.now(),
                PageRequest.of(0, 1)
                ).stream().findFirst().orElse(null);
    }

    public String findPublicAuthorName(String author) {
        String normalized = normalizeText(author, "");
        if (normalized.isBlank() || normalized.length() > MAX_TAXONOMY_FILTER_LENGTH) {
            return null;
        }
        return postRepository.findPublicAuthorNames(
                normalized,
                LocalDateTime.now(),
                PageRequest.of(0, 1)
        ).stream().findFirst().orElse(null);
    }

    public Page<Post> findPublishedByAuthor(String author, int page, int size) {
        String matched = findPublicAuthorName(author);
        if (matched == null) {
            return Page.empty(PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), PUBLICATION_DESC));
        }
        Specification<Post> specification = publicSpecification(null, null, null)
                .and((root, query, cb) -> cb.equal(cb.lower(root.get("author")), matched.toLowerCase(Locale.ROOT)));
        return postRepository.findAll(
                specification,
                PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), PUBLICATION_DESC)
        );
    }

    @Transactional
    public Post findById(Long id) {
        return findById(id, true);
    }

    @Transactional
    public Post findById(Long id, boolean trackView) {
        Post post = postRepository.findById(id)
                .orElseThrow(() -> new PostNotFoundException(id));
        if (!isPubliclyVisible(post)) {
            throw new PostNotFoundException(id);
        }
        if (trackView) {
            post.increaseViewCount();
        }
        return post;
    }

    @Transactional
    public PostDetailResponse findDetail(
            String key,
            boolean trackView,
            String clientAddress,
            String userAgent
    ) {
        Post post = findPublicByKey(key);
        if (trackView && viewTracker.shouldCount(post.getId(), clientAddress, userAgent)) {
            postRepository.incrementViewCount(post.getId());
            analyticsService.recordView(post.getId());
            entityManager.flush();
            entityManager.refresh(post);
        }

        LocalDateTime publicationTime = publicationTime(post);
        Specification<Post> visible = publicSpecification(null, null, null)
                .and((root, query, cb) -> cb.notEqual(root.get("id"), post.getId()));
        Specification<Post> older = visible.and((root, query, cb) ->
                cb.lessThan(publicationExpression(root, cb), publicationTime));
        Specification<Post> newer = visible.and((root, query, cb) ->
                cb.greaterThan(publicationExpression(root, cb), publicationTime));

        PostSummaryResponse previous = firstSummary(postRepository.findAll(
                older,
                PageRequest.of(0, 1, PUBLICATION_DESC)
        ));
        PostSummaryResponse next = firstSummary(postRepository.findAll(
                newer,
                PageRequest.of(0, 1, PUBLICATION_ASC)
        ));

        Specification<Post> relatedSpec = visible.and((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (post.getCategory() != null && !post.getCategory().isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")), post.getCategory().toLowerCase(Locale.ROOT)));
            }
            List<String> tagKeys = splitTags(post.getTags()).stream().map(this::normalizeTagKey).toList();
            if (!tagKeys.isEmpty()) {
                predicates.add(root.join("tagEntities", JoinType.LEFT).get("normalizedName").in(tagKeys));
                query.distinct(true);
            }
            return predicates.isEmpty() ? cb.conjunction() : cb.or(predicates.toArray(Predicate[]::new));
        });
        List<PostSummaryResponse> related = postRepository.findAll(
                relatedSpec,
                PageRequest.of(0, 3, PUBLICATION_DESC)
        ).stream().map(PostSummaryResponse::from).toList();

        return new PostDetailResponse(
                post.getId(), post.getSlug(), post.getTitle(), post.getSummary(), post.getContent(),
                post.getAuthor(), post.getCategory(), post.getTags(), post.getCoverImageUrl(),
                post.getReadingMinutes(), post.getViewCount(), post.getPublishedAt(), post.getCreatedAt(),
                post.getUpdatedAt(), previous, next, related
        );
    }

    public Post findPublicByKey(String key) {
        String normalizedKey = normalizeText(key, "");
        if (normalizedKey.isBlank() || normalizedKey.length() > MAX_POST_KEY_LENGTH) {
            throw new PostNotFoundException();
        }
        Post post = null;
        if (normalizedKey.matches("\\d+")) {
            try {
                post = postRepository.findById(Long.valueOf(normalizedKey)).orElse(null);
            } catch (NumberFormatException ignored) {
                // Numeric slugs may be larger than Long.MAX_VALUE; try the slug index next.
            }
        }
        if (post == null) {
            post = postRepository.findBySlug(normalizedKey)
                    .orElseThrow(() -> new PostNotFoundException(normalizedKey));
        }
        if (!isPubliclyVisible(post)) {
            throw new PostNotFoundException(normalizedKey);
        }
        return post;
    }

    @Transactional
    public Post create(PostRequest request) {
        Post post = new Post();
        applyRequest(post, request, true);
        syncTagEntities(post);
        Post saved = postRepository.save(post);
        if (saved.getStatus() == PostStatus.PUBLISHED) {
            eventPublisher.publishEvent(PostPublishedEvent.from(saved));
        }
        return saved;
    }

    @Transactional
    public Post update(Long id, PostRequest request) {
        Post post = postRepository.findById(id)
                .orElseThrow(() -> new PostNotFoundException(id));
        boolean wasPublished = post.getStatus() == PostStatus.PUBLISHED;
        applyRequest(post, request, false);
        syncTagEntities(post);
        if (!wasPublished && post.getStatus() == PostStatus.PUBLISHED) {
            eventPublisher.publishEvent(PostPublishedEvent.from(post));
        }
        return post;
    }

    @Transactional
    public void trash(Long id) {
        Post post = findAdminById(id);
        post.setStatus(PostStatus.TRASHED);
        post.setScheduledAt(null);
        post.setFeatured(false);
    }

    @Transactional
    public Post restore(Long id) {
        Post post = findAdminById(id);
        if (post.getStatus() != PostStatus.TRASHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "只有回收站中的文章可以恢复");
        }
        post.setStatus(PostStatus.DRAFT);
        return post;
    }

    @Transactional
    public void purge(Long id) {
        Post post = findAdminById(id);
        if (post.getStatus() != PostStatus.TRASHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请先将文章移入回收站");
        }
        commentRepository.deleteByPostId(id);
        postRepository.deleteById(id);
    }

    public Post findAdminById(Long id) {
        return postRepository.findById(id)
                .orElseThrow(() -> new PostNotFoundException(id));
    }

    public Page<Post> findAdminPosts(String queryText, String category, PostStatus status, int page, int size) {
        String normalizedQuery = normalizeFilter(queryText, MAX_SEARCH_QUERY_LENGTH, "搜索关键词")
                .toLowerCase(Locale.ROOT);
        String normalizedCategory = normalizeFilter(category, MAX_TAXONOMY_FILTER_LENGTH, "分类")
                .toLowerCase(Locale.ROOT);
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), 50),
                CREATED_DESC
        );
        Specification<Post> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (!normalizedCategory.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")), normalizedCategory));
            }
            if (!normalizedQuery.isBlank()) {
                String pattern = "%" + escapeLike(normalizedQuery) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("summary")), pattern, '\\'),
                        cb.like(cb.lower(root.get("author")), pattern, '\\')
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return postRepository.findAll(specification, pageable);
    }

    @Transactional(readOnly = true)
    public TaxonomyOverview taxonomy() {
        return new TaxonomyOverview(
                postRepository.findAdminCategoryCounts().stream().map(this::toItem).toList(),
                postRepository.findAdminTagCounts().stream().map(this::toItem).toList()
        );
    }

    @Transactional
    public TaxonomyOverview renameCategory(String source, String target) {
        String normalizedSource = normalizeText(source, "");
        String normalizedTarget = normalizeText(target, "");
        mutateCategoryPosts(normalizedSource, post -> post.setCategory(normalizedTarget));
        return taxonomy();
    }

    @Transactional
    public TaxonomyOverview deleteCategory(String source, String fallback) {
        String normalizedSource = normalizeText(source, "");
        String normalizedFallback = normalizeText(fallback, "未分类");
        mutateCategoryPosts(normalizedSource, post -> post.setCategory(normalizedFallback));
        return taxonomy();
    }

    @Transactional
    public TaxonomyOverview renameTag(String source, String target) {
        String normalizedSource = normalizeText(source, "");
        String normalizedTarget = normalizeText(target, "");
        mutateTagPosts(normalizeTagKey(normalizedSource), post -> {
            List<String> nextTags = splitTags(post.getTags()).stream()
                    .map(tag -> tag.equalsIgnoreCase(normalizedSource) ? normalizedTarget : tag)
                    .distinct()
                    .toList();
            post.setTags(String.join(", ", nextTags));
            syncTagEntities(post);
        });
        return taxonomy();
    }

    @Transactional
    public TaxonomyOverview deleteTag(String source) {
        String normalizedSource = normalizeText(source, "");
        mutateTagPosts(normalizeTagKey(normalizedSource), post -> {
            List<String> nextTags = splitTags(post.getTags()).stream()
                    .filter(tag -> !tag.equalsIgnoreCase(normalizedSource))
                    .toList();
            post.setTags(String.join(", ", nextTags));
            syncTagEntities(post);
        });
        return taxonomy();
    }

    @Scheduled(initialDelay = 5000, fixedDelay = 60000)
    @Transactional
    public void publishDuePosts() {
        LocalDateTime now = LocalDateTime.now();
        postRepository.findByStatusAndScheduledAtLessThanEqualOrderByScheduledAtAscIdAsc(
                PostStatus.SCHEDULED,
                now,
                PageRequest.of(0, SCHEDULED_PUBLICATION_BATCH_SIZE)
        ).forEach(post -> {
            post.setStatus(PostStatus.PUBLISHED);
            post.setPublishedAt(post.getScheduledAt());
            post.setScheduledAt(null);
            eventPublisher.publishEvent(PostPublishedEvent.from(post));
        });
    }

    private void applyRequest(Post post, PostRequest request, boolean creating) {
        post.setSlug(resolveSlug(request.slug(), request.title(), post.getId()));
        post.setTitle(request.title());
        post.setSummary(request.summary());
        post.setContent(request.content());
        post.setAuthor(request.author());
        post.setCategory(normalizeText(request.category(), "Notes"));
        post.setTags(normalizeTags(request.tags()));
        String coverImageUrl = normalizeText(request.coverImageUrl(), null);
        if (coverImageUrl == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请上传文章封面");
        }
        post.setCoverImageUrl(coverImageUrl);
        post.setFeatured(Boolean.TRUE.equals(request.featured()));

        PostStatus currentStatus = post.getStatus();
        PostStatus nextStatus = request.status();
        if (nextStatus == null) {
            nextStatus = creating ? PostStatus.DRAFT : post.getStatus();
        }
        if (nextStatus == PostStatus.TRASHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请使用回收站操作删除文章");
        }
        if (nextStatus == PostStatus.SCHEDULED) {
            if (request.scheduledAt() == null || !request.scheduledAt().isAfter(LocalDateTime.now())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "定时发布时间必须晚于当前时间");
            }
            post.setScheduledAt(request.scheduledAt());
        } else {
            post.setScheduledAt(null);
        }
        if (nextStatus == PostStatus.PUBLISHED
                && (creating || currentStatus != PostStatus.PUBLISHED || post.getPublishedAt() == null)) {
            post.setPublishedAt(LocalDateTime.now());
        }
        post.setStatus(nextStatus);
    }

    public boolean isPubliclyVisible(Post post) {
        if (post.getStatus() == PostStatus.PUBLISHED) {
            return true;
        }
        return post.getStatus() == PostStatus.SCHEDULED
                && post.getScheduledAt() != null
                && !post.getScheduledAt().isAfter(LocalDateTime.now());
    }

    public PublicPostStatsResponse publicStats() {
        LocalDateTime now = LocalDateTime.now();
        PostRepository.PublicPostAggregate aggregate = postRepository.aggregatePublicPosts(now);
        return new PublicPostStatsResponse(
                aggregate.getPosts(),
                aggregate.getCategories(),
                postRepository.countPublicTags(now),
                aggregate.getTotalReads()
        );
    }

    public SitemapCounts sitemapCounts() {
        LocalDateTime now = LocalDateTime.now();
        PostRepository.PublicPostAggregate aggregate = postRepository.aggregatePublicPosts(now);
        return new SitemapCounts(
                aggregate.getPosts(),
                aggregate.getCategories(),
                postRepository.countPublicTags(now),
                postRepository.countPublicAuthors(now)
        );
    }

    public List<SitemapPostEntry> findSitemapEntries(int page, int size) {
        int safeSize = Math.min(Math.max(1, size), 50_000);
        if (sitemapOffsetExceedsDatabaseLimit(page, safeSize)) {
            return List.of();
        }
        return postRepository.findSitemapEntries(
                LocalDateTime.now(),
                PageRequest.of(Math.max(0, page), safeSize)
        );
    }

    public List<String> findSitemapCategories(int page, int size) {
        int safeSize = Math.min(Math.max(1, size), 50_000);
        if (sitemapOffsetExceedsDatabaseLimit(page, safeSize)) {
            return List.of();
        }
        return postRepository.findPublicCategorySitemapPage(
                LocalDateTime.now(),
                PageRequest.of(Math.max(0, page), safeSize)
        );
    }

    public List<String> findSitemapTags(int page, int size) {
        int safeSize = Math.min(Math.max(1, size), 50_000);
        if (sitemapOffsetExceedsDatabaseLimit(page, safeSize)) {
            return List.of();
        }
        return postRepository.findPublicTagSitemapPage(
                LocalDateTime.now(),
                PageRequest.of(Math.max(0, page), safeSize)
        );
    }

    public List<String> findSitemapAuthors(int page, int size) {
        int safeSize = Math.min(Math.max(1, size), 50_000);
        if (sitemapOffsetExceedsDatabaseLimit(page, safeSize)) {
            return List.of();
        }
        return postRepository.findPublicAuthorSitemapPage(
                LocalDateTime.now(),
                PageRequest.of(Math.max(0, page), safeSize)
        );
    }

    private boolean sitemapOffsetExceedsDatabaseLimit(int page, int size) {
        return page > 0 && (long) page * size > Integer.MAX_VALUE;
    }

    public List<RssPostEntry> findRssEntries() {
        return postRepository.findRssEntries(LocalDateTime.now(), PageRequest.of(0, 20));
    }

    @Transactional
    public void ensureSlugsAndPublishedDates() {
        long afterId = 0;
        while (true) {
            List<Post> posts = postRepository.findPostsNeedingMetadataRepair(
                    afterId,
                    PageRequest.of(0, MAINTENANCE_BATCH_SIZE)
            );
            posts.forEach(post -> {
                if (post.getSlug() == null || post.getSlug().isBlank()) {
                    post.setSlug(resolveSlug(null, post.getTitle(), post.getId()));
                }
                if (post.getStatus() == PostStatus.PUBLISHED && post.getPublishedAt() == null) {
                    post.setPublishedAt(post.getCreatedAt());
                }
                syncTagEntities(post);
            });
            if (posts.isEmpty()) {
                return;
            }
            afterId = posts.get(posts.size() - 1).getId();
            entityManager.flush();
            entityManager.clear();
            if (posts.size() < MAINTENANCE_BATCH_SIZE) {
                return;
            }
        }
    }

    private void mutateCategoryPosts(String category, Consumer<Post> mutation) {
        long afterId = 0;
        while (true) {
            List<Post> posts = postRepository.findActiveByTaxonomyCategoryAfterId(
                    category,
                    afterId,
                    PageRequest.of(0, MAINTENANCE_BATCH_SIZE)
            );
            if (posts.isEmpty()) {
                return;
            }
            posts.forEach(mutation);
            afterId = posts.get(posts.size() - 1).getId();
            entityManager.flush();
            entityManager.clear();
            if (posts.size() < MAINTENANCE_BATCH_SIZE) {
                return;
            }
        }
    }

    private void mutateTagPosts(String normalizedName, Consumer<Post> mutation) {
        long afterId = 0;
        while (true) {
            List<Post> posts = postRepository.findActiveByNormalizedTagAfterId(
                    normalizedName,
                    afterId,
                    PageRequest.of(0, MAINTENANCE_BATCH_SIZE)
            );
            if (posts.isEmpty()) {
                return;
            }
            posts.forEach(mutation);
            afterId = posts.get(posts.size() - 1).getId();
            entityManager.flush();
            entityManager.clear();
            if (posts.size() < MAINTENANCE_BATCH_SIZE) {
                return;
            }
        }
    }

    private Specification<Post> publicSpecification(String queryText, String category, String tag) {
        return (root, query, cb) -> {
            LocalDateTime now = LocalDateTime.now();
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.or(
                    cb.equal(root.get("status"), PostStatus.PUBLISHED),
                    cb.and(
                            cb.equal(root.get("status"), PostStatus.SCHEDULED),
                            cb.isNotNull(root.get("scheduledAt")),
                            cb.lessThanOrEqualTo(root.get("scheduledAt"), now)
                    )
            ));
            String normalizedQuery = normalizeText(queryText, "").toLowerCase(Locale.ROOT);
            if (!normalizedQuery.isBlank()) {
                String pattern = "%" + escapeLike(normalizedQuery) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("summary")), pattern, '\\'),
                        cb.like(cb.lower(root.get("content")), pattern, '\\'),
                        cb.like(cb.lower(root.get("author")), pattern, '\\')
                ));
            }
            String normalizedCategory = normalizeText(category, "").toLowerCase(Locale.ROOT);
            if (!normalizedCategory.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")), normalizedCategory));
            }
            String normalizedTag = normalizeText(tag, "").toLowerCase(Locale.ROOT);
            if (!normalizedTag.isBlank()) {
                predicates.add(cb.equal(
                        root.join("tagEntities", JoinType.INNER).get("normalizedName"),
                        normalizeTagKey(normalizedTag)
                ));
                query.distinct(true);
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Expression<LocalDateTime> publicationExpression(jakarta.persistence.criteria.Root<Post> root, jakarta.persistence.criteria.CriteriaBuilder cb) {
        return cb.<LocalDateTime>coalesce().value(root.get("publishedAt")).value(root.get("createdAt"));
    }

    private LocalDateTime publicationTime(Post post) {
        return post.getPublishedAt() == null ? post.getCreatedAt() : post.getPublishedAt();
    }

    private PostSummaryResponse firstSummary(Page<Post> page) {
        return page.isEmpty() ? null : PostSummaryResponse.from(page.getContent().get(0));
    }

    private String resolveSlug(String requested, String title, Long currentId) {
        String base = slugify(normalizeText(requested, title));
        if (base.isBlank()) {
            base = currentId == null ? "article" : "article-" + currentId;
        }
        String candidate = base;
        int suffix = 2;
        while (currentId == null ? postRepository.existsBySlug(candidate) : postRepository.existsBySlugAndIdNot(candidate, currentId)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    private String slugify(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized.length() <= 140 ? normalized : normalized.substring(0, 140).replaceAll("-+$", "");
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private boolean matchesQuery(Post post, String query) {
        String normalized = normalizeText(query, "");
        if (normalized.isBlank()) {
            return true;
        }
        String keyword = normalized.toLowerCase(Locale.ROOT);
        return contains(post.getTitle(), keyword)
                || contains(post.getSummary(), keyword)
                || contains(post.getContent(), keyword)
                || contains(post.getAuthor(), keyword);
    }

    private boolean matchesCategory(Post post, String category) {
        String normalized = normalizeText(category, "");
        return normalized.isBlank()
                || normalizeText(post.getCategory(), "").equalsIgnoreCase(normalized);
    }

    private boolean matchesTag(Post post, String tag) {
        String normalized = normalizeText(tag, "");
        return normalized.isBlank()
                || splitTags(post.getTags()).stream().anyMatch(value -> value.equalsIgnoreCase(normalized));
    }

    private boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private String normalizeText(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    private String normalizeFilter(String value, int maxLength, String label) {
        String normalized = normalizeText(value, "");
        if (normalized.length() > maxLength) {
            throw new ApiException(HttpStatus.BAD_REQUEST, label + "不能超过 " + maxLength + " 个字符");
        }
        return normalized;
    }

    private String normalizeTags(String tags) {
        return String.join(", ", splitTags(tags));
    }

    private List<String> splitTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return Arrays.stream(tags.split("[,，]"))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .map(value -> value.length() <= 40 ? value : value.substring(0, 40))
                .distinct()
                .toList();
    }

    private void syncTagEntities(Post post) {
        LinkedHashSet<PostTag> entities = new LinkedHashSet<>();
        for (String name : splitTags(post.getTags())) {
            String normalizedName = normalizeTagKey(name);
            PostTag tag = tagRepository.findByNormalizedName(normalizedName).orElseGet(() -> {
                PostTag created = new PostTag();
                created.setName(name);
                created.setNormalizedName(normalizedName);
                return tagRepository.save(created);
            });
            entities.add(tag);
        }
        post.setTagEntities(entities);
    }

    private String normalizeTagKey(String value) {
        return Normalizer.normalize(normalizeText(value, ""), Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
    }

    private TaxonomyItem toItem(PostRepository.TaxonomyCount count) {
        return new TaxonomyItem(count.getName(), count.getPostCount());
    }
}
