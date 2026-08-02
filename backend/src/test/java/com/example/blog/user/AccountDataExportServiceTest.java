package com.example.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.blog.auth.AuthTokenRepository;
import com.example.blog.comment.CommentRepository;
import com.example.blog.comment.CommentStatus;
import com.example.blog.post.PostBookmarkRepository;
import com.example.blog.post.PostLikeRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AccountDataExportServiceTest {
    @Test
    void exportUsesLightweightOwnerScopedDatabaseRecords() {
        UserRepository userRepository = mock(UserRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        PostLikeRepository likeRepository = mock(PostLikeRepository.class);
        PostBookmarkRepository bookmarkRepository = mock(PostBookmarkRepository.class);
        AuthTokenRepository tokenRepository = mock(AuthTokenRepository.class);
        UserAccount user = new UserAccount();
        user.setUsername("member");
        user.setDisplayName("Member");
        user.setEmail("member@example.test");
        user.onCreate();
        LocalDateTime createdAt = LocalDateTime.of(2026, 8, 2, 1, 0);
        AccountCommentData comment = new AccountCommentData(
                9L, 3L, "Post", "Member", "Comment", CommentStatus.APPROVED, false, createdAt
        );
        AccountInteractionData interaction = new AccountInteractionData(3L, "Post", createdAt);
        AccountSessionData session = new AccountSessionData(
                5L, createdAt, createdAt, createdAt.plusDays(7), "127.0.0.1", "browser"
        );
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(commentRepository.findAccountExportByUserId(7L)).thenReturn(List.of(comment));
        when(likeRepository.findAccountExportByUserId(7L)).thenReturn(List.of(interaction));
        when(bookmarkRepository.findAccountExportByUserId(7L)).thenReturn(List.of(interaction));
        when(tokenRepository.findAccountExportByUserId(any(Long.class), any(LocalDateTime.class)))
                .thenReturn(List.of(session));
        AccountDataExportService service = new AccountDataExportService(
                userRepository, commentRepository, likeRepository, bookmarkRepository, tokenRepository
        );

        AccountDataExport export = service.export(7L);

        assertThat(export.profile().username()).isEqualTo("member");
        assertThat(export.comments()).containsExactly(comment);
        assertThat(export.likes()).containsExactly(interaction);
        assertThat(export.bookmarks()).containsExactly(interaction);
        assertThat(export.sessions()).containsExactly(session);
        verify(commentRepository).findAccountExportByUserId(7L);
        verify(likeRepository).findAccountExportByUserId(7L);
        verify(bookmarkRepository).findAccountExportByUserId(7L);
        verify(tokenRepository).findAccountExportByUserId(any(Long.class), any(LocalDateTime.class));
    }
}
