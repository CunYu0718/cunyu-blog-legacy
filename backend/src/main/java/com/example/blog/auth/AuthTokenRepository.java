package com.example.blog.auth;

import com.example.blog.user.AccountSessionData;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {
    @EntityGraph(attributePaths = "user")
    Optional<AuthToken> findByTokenHashAndRevokedAtIsNull(String tokenHash);

    @Modifying
    @Query("update AuthToken token set token.revokedAt = :revokedAt where token.user.id = :userId and token.revokedAt is null")
    void revokeActiveTokensForUser(Long userId, LocalDateTime revokedAt);

    void deleteByUserId(Long userId);

    @Query("""
            select new com.example.blog.auth.SessionResponse(
                token.id, case when token.id = :currentId then true else false end,
                token.ipAddress, token.userAgent, token.createdAt, token.lastUsedAt, token.expiresAt
            )
            from AuthToken token
            where token.user.id = :userId and token.revokedAt is null and token.expiresAt > :now
            order by token.createdAt desc, token.id desc
            """)
    List<SessionResponse> findActiveSessionResponses(Long userId, Long currentId, LocalDateTime now);

    @Query("""
            select new com.example.blog.user.AccountSessionData(
                token.id, token.createdAt, token.lastUsedAt, token.expiresAt, token.ipAddress, token.userAgent
            )
            from AuthToken token
            where token.user.id = :userId and token.revokedAt is null and token.expiresAt > :now
            order by token.createdAt desc, token.id desc
            """)
    List<AccountSessionData> findAccountExportByUserId(Long userId, LocalDateTime now);

    @Query("""
            select token.id from AuthToken token
            where token.user.id = :userId and token.revokedAt is null and token.expiresAt > :now
            order by token.createdAt desc, token.id desc
            """)
    List<Long> findActiveSessionIds(
            @Param("userId") Long userId,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update AuthToken token set token.revokedAt = :now
            where token.user.id = :userId
              and token.revokedAt is null
              and token.expiresAt > :now
              and token.id not in :retainedIds
            """)
    int revokeActiveSessionsExcept(
            @Param("userId") Long userId,
            @Param("retainedIds") List<Long> retainedIds,
            @Param("now") LocalDateTime now
    );

    void deleteByExpiresAtBefore(LocalDateTime cutoff);
}
