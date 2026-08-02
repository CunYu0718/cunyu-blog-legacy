package com.example.blog.comment;

import com.example.blog.common.ApiException;
import com.example.blog.post.Post;
import com.example.blog.post.PostService;
import com.example.blog.auth.AuthenticatedUser;
import com.example.blog.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentService {
    private final CommentRepository commentRepository;
    private final PostService postService;
    private final CommentNotificationService notificationService;
    private final UserRepository userRepository;

    public CommentService(
            CommentRepository commentRepository,
            PostService postService,
            CommentNotificationService notificationService,
            UserRepository userRepository
    ) {
        this.commentRepository = commentRepository;
        this.postService = postService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public Page<PublicCommentResponse> approvedForPost(Long postId, int page, int size) {
        postService.findById(postId, false);
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        return commentRepository.findByPostIdAndStatusOrderByPinnedDescCreatedAtAscIdAsc(
                postId,
                CommentStatus.APPROVED,
                pageable
        ).map(PublicCommentResponse::from);
    }

    @Transactional
    public CommentResponse create(Long postId, CommentRequest request, AuthenticatedUser currentUser) {
        Post post = postService.findById(postId, false);
        Comment comment = new Comment();
        comment.setPost(post);
        boolean emailNotificationsEnabled = notificationService.isEnabled();
        if (currentUser != null) {
            var account = userRepository.findById(currentUser.id())
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在"));
            comment.setUser(account);
            comment.setAuthorName(account.getDisplayName());
            comment.setEmail(emailNotificationsEnabled ? account.getEmail() : null);
        } else {
            if (request.authorName() == null || request.authorName().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "请输入昵称");
            }
            comment.setAuthorName(request.authorName().trim());
            comment.setEmail(emailNotificationsEnabled ? normalizeEmail(request.email()) : null);
        }
        comment.setContent(request.content().trim());
        comment.setReplyNotifications(emailNotificationsEnabled && Boolean.TRUE.equals(request.notifyReplies()));
        if (request.parentId() != null) {
            Comment parent = commentRepository.findById(request.parentId())
                    .filter(value -> value.getPost().getId().equals(postId))
                    .filter(value -> value.getStatus() == CommentStatus.APPROVED)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "回复的评论不存在"));
            comment.setParent(parent);
        }
        comment.setStatus(CommentStatus.PENDING);
        CommentResponse response = CommentResponse.from(commentRepository.save(comment));
        notificationService.notifyPending(response);
        return response;
    }

    public Page<Comment> findAll(CommentStatus status, Long postId, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        if (postId != null && status != null) {
            return commentRepository.findByPostIdAndStatusOrderByCreatedAtDescIdDesc(postId, status, pageable);
        }
        if (postId != null) {
            return commentRepository.findByPostIdOrderByCreatedAtDescIdDesc(postId, pageable);
        }
        if (status != null) {
            return commentRepository.findByStatusOrderByCreatedAtDescIdDesc(status, pageable);
        }
        return commentRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
    }

    @Transactional
    public CommentResponse review(Long id, CommentReviewRequest request) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "评论不存在"));
        comment.setStatus(request.status());
        if (request.status() != CommentStatus.APPROVED) {
            comment.setPinned(false);
        }
        CommentResponse response = CommentResponse.from(comment);
        if (request.status() == CommentStatus.APPROVED) {
            notificationService.notifyApproved(response);
            Comment parent = comment.getParent();
            if (parent != null && Boolean.TRUE.equals(parent.getReplyNotifications())
                    && parent.getEmail() != null && !parent.getEmail().isBlank()
                    && !parent.getEmail().equalsIgnoreCase(comment.getEmail() == null ? "" : comment.getEmail())) {
                notificationService.notifyReplyApproved(
                        parent.getEmail(), comment.getAuthorName(), response.postTitle(), response.postId());
            }
        }
        return response;
    }

    @Transactional
    public CommentResponse setPinned(Long id, boolean pinned) {
        Comment comment = commentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "评论不存在"));
        if (pinned && comment.getStatus() != CommentStatus.APPROVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "只有已通过的评论可以置顶");
        }
        comment.setPinned(pinned);
        return CommentResponse.from(comment);
    }

    public void delete(Long id) {
        if (!commentRepository.existsById(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "评论不存在");
        }
        commentRepository.deleteById(id);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase();
    }
}
