package com.example.blog.auth;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationEmailCodeRepository extends JpaRepository<RegistrationEmailCode, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select code from RegistrationEmailCode code where code.email = :email")
    Optional<RegistrationEmailCode> findByEmailForUpdate(@Param("email") String email);

    void deleteByExpiresAtBefore(LocalDateTime cutoff);
}
