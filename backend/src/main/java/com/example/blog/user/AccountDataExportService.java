package com.example.blog.user;

import com.example.blog.auth.AuthTokenRepository;
import com.example.blog.comment.CommentRepository;
import com.example.blog.common.ApiException;
import com.example.blog.post.PostBookmarkRepository;
import com.example.blog.post.PostLikeRepository;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountDataExportService {
    private final UserRepository userRepository;
    private final CommentRepository commentRepository;
    private final PostLikeRepository likeRepository;
    private final PostBookmarkRepository bookmarkRepository;
    private final AuthTokenRepository tokenRepository;

    public AccountDataExportService(
            UserRepository userRepository,
            CommentRepository commentRepository,
            PostLikeRepository likeRepository,
            PostBookmarkRepository bookmarkRepository,
            AuthTokenRepository tokenRepository
    ) {
        this.userRepository = userRepository;
        this.commentRepository = commentRepository;
        this.likeRepository = likeRepository;
        this.bookmarkRepository = bookmarkRepository;
        this.tokenRepository = tokenRepository;
    }

    @Transactional(readOnly = true)
    public AccountDataExport export(Long userId) {
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "账号不存在"));
        var comments = commentRepository.findAccountExportByUserId(userId);
        var likes = likeRepository.findAccountExportByUserId(userId);
        var bookmarks = bookmarkRepository.findAccountExportByUserId(userId);
        var sessions = tokenRepository.findAccountExportByUserId(userId, LocalDateTime.now());
        return new AccountDataExport(
                LocalDateTime.now(),
                new AccountDataExport.Profile(
                        user.getUsername(), user.getDisplayName(), user.getEmail(), user.getEmailVerifiedAt(),
                        user.getPrivacyAcceptedAt(), user.getPrivacyVersion(), user.getCreatedAt()),
                comments, likes, bookmarks, sessions
        );
    }
}
