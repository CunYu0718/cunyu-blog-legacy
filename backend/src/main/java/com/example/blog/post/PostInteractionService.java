package com.example.blog.post;

import com.example.blog.common.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostInteractionService {
    private final PostService postService;
    private final PostLikeRepository likeRepository;
    private final PostBookmarkRepository bookmarkRepository;

    public PostInteractionService(
            PostService postService,
            PostLikeRepository likeRepository,
            PostBookmarkRepository bookmarkRepository
    ) {
        this.postService = postService;
        this.likeRepository = likeRepository;
        this.bookmarkRepository = bookmarkRepository;
    }

    public PostEngagementResponse engagement(String key, Long userId) {
        Post post = postService.findPublicByKey(key);
        return response(post.getId(), userId);
    }

    @Transactional
    public PostEngagementResponse like(String key, Long userId) {
        Post post = postService.findPublicByKey(key);
        likeRepository.insertOrKeep(post.getId(), userId);
        return response(post.getId(), userId);
    }

    @Transactional
    public PostEngagementResponse unlike(String key, Long userId) {
        Post post = postService.findPublicByKey(key);
        likeRepository.deleteForUserAndPost(post.getId(), userId);
        return response(post.getId(), userId);
    }

    @Transactional
    public PostEngagementResponse bookmark(String key, Long userId) {
        Post post = postService.findPublicByKey(key);
        bookmarkRepository.insertOrKeep(post.getId(), userId);
        return response(post.getId(), userId);
    }

    @Transactional
    public PostEngagementResponse removeBookmark(String key, Long userId) {
        Post post = postService.findPublicByKey(key);
        bookmarkRepository.deleteForUserAndPost(post.getId(), userId);
        return response(post.getId(), userId);
    }

    public PageResponse<BookmarkedPostResponse> bookmarks(Long userId, int page, int size) {
        return PageResponse.from(
                bookmarkRepository.findByUserIdOrderByCreatedAtDescIdDesc(
                        userId,
                        PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50))
                ),
                BookmarkedPostResponse::from
        );
    }

    private PostEngagementResponse response(Long postId, Long userId) {
        return new PostEngagementResponse(
                likeRepository.countByPostId(postId),
                userId != null && likeRepository.existsByPostIdAndUserId(postId, userId),
                userId != null && bookmarkRepository.existsByPostIdAndUserId(postId, userId)
        );
    }
}
