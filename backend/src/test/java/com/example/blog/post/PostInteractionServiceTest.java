package com.example.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

class PostInteractionServiceTest {
    @Test
    void bookmarksUseStableBoundedPagination() {
        PostBookmarkRepository bookmarkRepository = mock(PostBookmarkRepository.class);
        when(bookmarkRepository.findByUserIdOrderByCreatedAtDescIdDesc(any(Long.class), any(Pageable.class)))
                .thenReturn(Page.empty());
        PostInteractionService service = new PostInteractionService(
                mock(PostService.class), mock(PostLikeRepository.class), bookmarkRepository
        );

        var response = service.bookmarks(7L, -1, 500);

        assertThat(response.page()).isZero();
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(bookmarkRepository).findByUserIdOrderByCreatedAtDescIdDesc(any(Long.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void interactionWritesUseDatabaseLevelIdempotency() {
        PostService postService = mock(PostService.class);
        PostLikeRepository likeRepository = mock(PostLikeRepository.class);
        PostBookmarkRepository bookmarkRepository = mock(PostBookmarkRepository.class);
        Post post = mock(Post.class);
        when(post.getId()).thenReturn(7L);
        when(postService.findPublicByKey("post")).thenReturn(post);
        when(likeRepository.countByPostId(7L)).thenReturn(1L);
        when(likeRepository.existsByPostIdAndUserId(7L, 11L)).thenReturn(true);
        when(bookmarkRepository.existsByPostIdAndUserId(7L, 11L)).thenReturn(true);
        PostInteractionService service = new PostInteractionService(
                postService, likeRepository, bookmarkRepository
        );

        assertThat(service.like("post", 11L).liked()).isTrue();
        assertThat(service.bookmark("post", 11L).bookmarked()).isTrue();
        service.unlike("post", 11L);
        service.removeBookmark("post", 11L);

        verify(likeRepository).insertOrKeep(7L, 11L);
        verify(bookmarkRepository).insertOrKeep(7L, 11L);
        verify(likeRepository).deleteForUserAndPost(7L, 11L);
        verify(bookmarkRepository).deleteForUserAndPost(7L, 11L);
    }
}
