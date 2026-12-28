package com.shadiwaley.server.auth.infrastructure.repository;

import com.shadiwaley.server.auth.infrastructure.entity.OtpSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface OtpSessionRepository extends JpaRepository<OtpSession, UUID> {

    Optional<OtpSession> findByTempToken(UUID tempToken);

    @Modifying
    @Query("""
            update OtpSession session set session.verified = true
            where session.id = :id and session.verified = false
              and session.attemptCount < :maxAttempts and session.expiresAt > :now
            """)
    int consumeIfUsable(@Param("id") UUID id, @Param("maxAttempts") int maxAttempts,
                        @Param("now") Instant now);

    Optional<OtpSession> findTopByPhoneOrderByCreatedAtDesc(String phone);

    long countByPhoneAndCreatedAtAfter(String phone, Instant after);
}
