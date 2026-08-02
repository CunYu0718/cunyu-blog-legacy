package com.example.blog.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TotpRecoveryCodeRepository extends JpaRepository<TotpRecoveryCode, Long> {
    void deleteByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select code from TotpRecoveryCode code where code.user.id = :userId and code.codeHash = :hash and code.usedAt is null")
    Optional<TotpRecoveryCode> findUnusedForUpdate(@Param("userId") Long userId, @Param("hash") String hash);
}
