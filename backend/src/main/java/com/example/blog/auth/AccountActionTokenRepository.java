package com.example.blog.auth;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountActionTokenRepository extends JpaRepository<AccountActionToken, Long> {
    void deleteByUserIdAndType(Long userId, AccountActionType type);

    void deleteByExpiresAtBefore(LocalDateTime cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from AccountActionToken token where token.tokenHash = :hash and token.type = :type and token.consumedAt is null")
    Optional<AccountActionToken> findActiveForUpdate(
            @Param("hash") String hash,
            @Param("type") AccountActionType type
    );
}
