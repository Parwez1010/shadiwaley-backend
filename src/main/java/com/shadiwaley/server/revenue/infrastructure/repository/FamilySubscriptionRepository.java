package com.shadiwaley.server.revenue.infrastructure.repository;

import com.shadiwaley.server.revenue.domain.RevenuePaymentStatus;
import com.shadiwaley.server.revenue.infrastructure.entity.FamilySubscription;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FamilySubscriptionRepository extends JpaRepository<FamilySubscription, UUID> {

    Optional<FamilySubscription> findByBusinessId(String businessId);

    Optional<FamilySubscription> findByBusinessIdIgnoreCase(String businessId);

    Optional<FamilySubscription> findTopByUserAccountIdAndCurrentSubscriptionTrueOrderByCreatedAtDesc(UUID userId);

    List<FamilySubscription> findByUserAccountIdInAndCurrentSubscriptionTrueOrderByCreatedAtDesc(Collection<UUID> userIds);

    Optional<FamilySubscription> findTopByUserProfileIdAndCurrentSubscriptionTrueOrderByCreatedAtDesc(UUID profileId);

    long countBySubscriptionStatus(SubscriptionStatus status);

    long countByPaymentStatus(RevenuePaymentStatus status);
    Optional<FamilySubscription> findFirstByUserAccountIdAndCurrentSubscriptionTrue(UUID userAccountId);

    long countByPlanCodeAndSubscriptionStatus(
            String planCode,
            SubscriptionStatus subscriptionStatus
    );
}