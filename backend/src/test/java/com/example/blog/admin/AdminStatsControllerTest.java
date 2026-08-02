package com.example.blog.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.auth.AuthService;
import com.example.blog.comment.CommentRepository;
import com.example.blog.comment.CommentStatus;
import com.example.blog.post.PostRepository;
import com.example.blog.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class AdminStatsControllerTest {
    @Test
    void dashboardStatsUseTheDatabaseAggregateAfterServerAuthorization() {
        AuthService authService = mock(AuthService.class);
        PostRepository postRepository = mock(PostRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        AnalyticsService analyticsService = mock(AnalyticsService.class);
        PostRepository.AdminPostAggregate posts = mock(PostRepository.AdminPostAggregate.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(postRepository.aggregateAdminPosts()).thenReturn(posts);
        when(posts.getPosts()).thenReturn(12L);
        when(posts.getPublishedPosts()).thenReturn(7L);
        when(posts.getDraftPosts()).thenReturn(2L);
        when(posts.getScheduledPosts()).thenReturn(1L);
        when(posts.getTrashedPosts()).thenReturn(2L);
        when(posts.getCategories()).thenReturn(4L);
        when(posts.getFeaturedPosts()).thenReturn(3L);
        when(posts.getTotalReads()).thenReturn(2048L);
        when(postRepository.countAdminTags()).thenReturn(6L);
        when(commentRepository.count()).thenReturn(10L);
        when(commentRepository.countByStatus(CommentStatus.PENDING)).thenReturn(2L);
        when(userRepository.count()).thenReturn(5L);
        AdminStatsController controller = new AdminStatsController(
                authService, postRepository, commentRepository, userRepository, analyticsService
        );

        AdminStatsResponse response = controller.stats(request);

        assertThat(response).isEqualTo(new AdminStatsResponse(
                12, 7, 2, 1, 2, 4, 6, 3, 2048, 10, 2, 5
        ));
        verify(authService).requireStaff(request);
        verify(postRepository).aggregateAdminPosts();
    }
}
