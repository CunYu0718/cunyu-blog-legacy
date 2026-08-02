package com.example.blog.comment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.post.Post;
import com.example.blog.post.PostService;
import com.example.blog.user.UserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {
    @Mock private CommentRepository commentRepository;
    @Mock private PostService postService;
    @Mock private CommentNotificationService notificationService;
    @Mock private UserRepository userRepository;

    @InjectMocks private CommentService commentService;

    @Test
    void publicCommentsAreChronologicalAndStrictlyBounded() {
        Post post = new Post();
        post.setTitle("Article");
        Comment comment = new Comment();
        comment.setPost(post);
        comment.setAuthorName("Reader");
        comment.setContent("A useful comment");
        comment.setStatus(CommentStatus.APPROVED);
        comment.onCreate();
        when(postService.findById(1L, false)).thenReturn(post);
        when(commentRepository.findByPostIdAndStatusOrderByPinnedDescCreatedAtAscIdAsc(
                any(), any(), any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(comment), PageRequest.of(0, 50), 51));

        var result = commentService.approvedForPost(1L, -1, 500);

        assertThat(result.getContent()).singleElement()
                .extracting(PublicCommentResponse::authorName)
                .isEqualTo("Reader");
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(commentRepository).findByPostIdAndStatusOrderByPinnedDescCreatedAtAscIdAsc(
                eq(1L),
                eq(CommentStatus.APPROVED),
                pageable.capture()
        );
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void disabledEmailNotificationsDoNotStoreGuestEmailOrConsent() {
        Post post = new Post();
        post.setTitle("Article");
        when(postService.findById(1L, false)).thenReturn(post);
        when(notificationService.isEnabled()).thenReturn(false);
        when(commentRepository.save(any(Comment.class))).thenAnswer(call -> call.getArgument(0));

        commentService.create(1L, new CommentRequest(
                "Reader",
                "reader@example.com",
                true,
                "A useful comment",
                null,
                ""
        ), null);

        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        org.mockito.Mockito.verify(commentRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isNull();
        assertThat(captor.getValue().getReplyNotifications()).isFalse();
    }

    @Test
    void onlyApprovedCommentsCanBePinnedAndReviewingAwayClearsPin() {
        Post post = new Post();
        post.setTitle("Article");
        Comment comment = new Comment();
        comment.setPost(post);
        comment.setAuthorName("Reader");
        comment.setContent("A useful comment");
        comment.setStatus(CommentStatus.PENDING);
        comment.onCreate();
        when(commentRepository.findById(4L)).thenReturn(java.util.Optional.of(comment));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> commentService.setPinned(4L, true))
                .isInstanceOf(com.example.blog.common.ApiException.class)
                .hasMessage("只有已通过的评论可以置顶");

        commentService.review(4L, new CommentReviewRequest(CommentStatus.APPROVED));
        assertThat(commentService.setPinned(4L, true).pinned()).isTrue();
        commentService.review(4L, new CommentReviewRequest(CommentStatus.REJECTED));
        assertThat(comment.getPinned()).isFalse();
    }

    @Test
    void adminCommentsUseStableBoundedPaginationForEveryFilterCombination() {
        when(commentRepository.findByPostIdAndStatusOrderByCreatedAtDescIdDesc(
                any(), any(), any(Pageable.class)
        )).thenReturn(Page.empty());
        when(commentRepository.findByPostIdOrderByCreatedAtDescIdDesc(any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(commentRepository.findByStatusOrderByCreatedAtDescIdDesc(any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(commentRepository.findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class)))
                .thenReturn(Page.empty());

        commentService.findAll(CommentStatus.PENDING, 1L, -1, 500);
        commentService.findAll(null, 1L, -1, 500);
        commentService.findAll(CommentStatus.PENDING, null, -1, 500);
        commentService.findAll(null, null, -1, 500);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(commentRepository).findByPostIdAndStatusOrderByCreatedAtDescIdDesc(
                eq(1L), eq(CommentStatus.PENDING), pageable.capture()
        );
        verify(commentRepository).findByPostIdOrderByCreatedAtDescIdDesc(eq(1L), any(Pageable.class));
        verify(commentRepository).findByStatusOrderByCreatedAtDescIdDesc(
                eq(CommentStatus.PENDING), any(Pageable.class)
        );
        verify(commentRepository).findAllByOrderByCreatedAtDescIdDesc(any(Pageable.class));
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
    }
}
