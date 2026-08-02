package com.example.blog.user;

import java.time.LocalDateTime;
import java.util.List;

public record AccountDataExport(
        LocalDateTime exportedAt,
        Profile profile,
        List<AccountCommentData> comments,
        List<AccountInteractionData> likes,
        List<AccountInteractionData> bookmarks,
        List<AccountSessionData> sessions
) {
    public record Profile(
            String username,
            String displayName,
            String email,
            LocalDateTime emailVerifiedAt,
            LocalDateTime privacyAcceptedAt,
            String privacyVersion,
            LocalDateTime createdAt
    ) {
    }

}
