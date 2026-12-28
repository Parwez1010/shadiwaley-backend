package com.shadiwaley.server.notification.infrastructure.repository;

import com.shadiwaley.server.notification.infrastructure.entity.UserNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserNotificationRepository extends JpaRepository<UserNotification, UUID> {

    List<UserNotification> findByUserAccountIdOrderByCreatedAtDesc(UUID userAccountId);

    Page<UserNotification> findByUserAccountIdOrderByCreatedAtDesc(
            UUID userAccountId,
            Pageable pageable
    );

    Page<UserNotification> findByUserAccountIdOrderByCreatedAtDescIdDesc(UUID userAccountId, Pageable pageable);

    @Modifying
    @Query("update UserNotification n set n.read = true, n.readAt = :now where n.userAccount.id = :userId and n.read = false")
    void markAllUnreadAsRead(UUID userId, Instant now);

    @Modifying
    @Query(value = """
            INSERT INTO user_notification(user_account_id, type, title, message, action_url, reference_id, delivery_key)
            SELECT o.user_id, 'CONFIRMATION_REQUIRED', 'Family confirmation needed',
                   CASE o.kind WHEN 'WALI' THEN 'Review your Family / Wali confirmation.'
                               WHEN 'MEETING' THEN 'Review the proposed family meeting.'
                               WHEN 'ENGAGEMENT' THEN 'Review the proposed engagement date.'
                               ELSE 'Review the proposed Nikah date.' END,
                   CASE WHEN o.proposal_id IS NULL THEN concat('/profiles/', o.target_profile_id)
                        ELSE concat('/customer/rishtas?update=', o.proposal_id) END,
                   coalesce(o.proposal_id, o.target_profile_id), o.delivery_key
            FROM customer_confirmation_obligation o WHERE o.user_id = :userId
            ORDER BY o.delivery_key
            ON CONFLICT (user_account_id, delivery_key) WHERE delivery_key IS NOT NULL DO NOTHING
            """, nativeQuery = true)
    void deliverPendingConfirmations(UUID userId);

    @Modifying
    @Query(value = """
            UPDATE user_notification n SET action_url = NULL, reference_id = NULL, read = true,
                                          read_at = coalesce(n.read_at, now())
            WHERE n.user_account_id = :userId AND n.type = 'CONFIRMATION_REQUIRED' AND n.action_url IS NOT NULL
              AND NOT EXISTS (
                  SELECT 1 FROM customer_confirmation_obligation o
                  WHERE o.user_id = :userId AND o.delivery_key = n.delivery_key)
            """, nativeQuery = true)
    void retireResolvedConfirmations(UUID userId);

    Optional<UserNotification> findByIdAndUserAccountId(UUID id, UUID userAccountId);

    long countByUserAccountIdAndReadFalse(UUID userAccountId);

    List<UserNotification> findByUserAccountIdAndReadFalse(UUID userAccountId);
}
