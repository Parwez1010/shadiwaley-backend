package com.shadiwaley.server.revenue.application.service;

import com.shadiwaley.server.revenue.domain.RevenuePaymentStatus;
import com.shadiwaley.server.revenue.infrastructure.entity.FamilySubscription;
import com.shadiwaley.server.revenue.infrastructure.repository.FamilySubscriptionRepository;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubscriptionEntitlementService {
    private final FamilySubscriptionRepository subscriptions;
    @Transactional(readOnly = true)
    public FamilySubscription current(UUID userId) {
        if (userId == null) return null;
        return subscriptions.findFirstByUserAccountIdAndCurrentSubscriptionTrue(userId)
                .filter(s -> isEffective(s, Instant.now())).orElse(null);
    }
    public static boolean isEffective(FamilySubscription s, Instant now) {
        return s != null && s.isCurrentSubscription() && s.getSubscriptionStatus() == SubscriptionStatus.ACTIVE
                && s.getStartAt() != null && !s.getStartAt().isAfter(now)
                && (s.getEndAt() == null || s.getEndAt().isAfter(now))
                && ((s.getPaymentStatus() == RevenuePaymentStatus.PAID && s.getAmount().signum() > 0)
                || ("FREE_ONBOARDING".equals(s.getPlanCode()) && s.getAmount().signum() == 0
                && s.getPaymentStatus() == RevenuePaymentStatus.NOT_REQUIRED));
    }
}
