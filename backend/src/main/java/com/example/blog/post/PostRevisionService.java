package com.example.blog.post;

import com.example.blog.common.ApiException;
import com.example.blog.user.UserAccount;
import com.example.blog.user.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostRevisionService {
    private final PostRevisionRepository revisionRepository;
    private final PostRepository postRepository;
    private final UserService userService;

    public PostRevisionService(
            PostRevisionRepository revisionRepository,
            PostRepository postRepository,
            UserService userService
    ) {
        this.revisionRepository = revisionRepository;
        this.postRepository = postRepository;
        this.userService = userService;
    }

    @Transactional
    public void capture(Post post, Long editorId) {
        UserAccount editor = userService.findAccount(editorId);
        revisionRepository.save(PostRevision.capture(post, editor));
    }

    @Transactional(readOnly = true)
    public Page<PostRevisionResponse> list(Long postId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 30));
        return revisionRepository.findSummariesByPostId(postId, pageable);
    }

    @Transactional
    public Post restore(Long postId, Long revisionId, Long editorId) {
        Post post = postRepository.findById(postId).orElseThrow(() -> new PostNotFoundException(postId));
        PostRevision revision = revisionRepository.findById(revisionId)
                .filter(value -> value.getPost().getId().equals(postId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "历史版本不存在"));
        capture(post, editorId);
        post.setTitle(revision.getTitle());
        post.setSummary(revision.getSummary());
        post.setContent(revision.getContent());
        post.setAuthor(revision.getAuthor());
        post.setCategory(revision.getCategory());
        post.setTags(revision.getTags());
        post.setCoverImageUrl(revision.getCoverImageUrl());
        post.setFeatured(revision.getFeatured());
        boolean validSchedule = revision.getStatus() == PostStatus.SCHEDULED
                && revision.getScheduledAt() != null
                && revision.getScheduledAt().isAfter(java.time.LocalDateTime.now());
        PostStatus restoredStatus = revision.getStatus() == PostStatus.TRASHED
                ? PostStatus.DRAFT
                : (revision.getStatus() == PostStatus.SCHEDULED && !validSchedule ? PostStatus.DRAFT : revision.getStatus());
        post.setStatus(restoredStatus);
        post.setScheduledAt(validSchedule ? revision.getScheduledAt() : null);
        return post;
    }
}
