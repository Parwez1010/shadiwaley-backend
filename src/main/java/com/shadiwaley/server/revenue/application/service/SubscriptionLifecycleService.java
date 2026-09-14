package com.shadiwaley.server.revenue.application.service;

import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.revenue.domain.*;
import com.shadiwaley.server.revenue.infrastructure.entity.*;
import com.shadiwaley.server.revenue.infrastructure.repository.*;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubscriptionLifecycleService {
    private final EntityManager entityManager;
    private final FamilySubscriptionRepository subscriptions;
    private final PlanPricingService pricing;

    @Transactional
    public FamilySubscription provisionFree(UserProfile profile) {
        // Registration may have just persisted the account/profile in this same transaction.
        entityManager.flush();
        return create(profile.getUserAccount(), profile, pricing.acceptedVersion("FREE_ONBOARDING", null),
                SubscriptionSource.FAMILY_ONBOARDING, "Free onboarding entitlement");
    }

    /** All entitlement writers take this stable account lock before touching payments. */
    public UserAccount lockFamily(UUID userId) {
        UserAccount user = entityManager.find(UserAccount.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (user == null) throw new EntityNotFoundException("Family not found");
        entityManager.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return user;
    }

    @Transactional
    public FamilySubscription create(UserAccount user, UserProfile profile, RevenuePlanVersion version,
                                     SubscriptionSource source, String note) {
        user = lockFamily(user.getId());
        if (!profile.getUserAccount().getId().equals(user.getId()))
            throw new IllegalArgumentException("Profile does not belong to family");
        boolean free = "FREE_ONBOARDING".equals(version.getPlan().getCode());
        if (free ? version.getAmount().signum() != 0 : version.getAmount().signum() <= 0)
            throw new IllegalArgumentException("Invalid published plan amount");
        if (free) {
            FamilySubscription current = current(user.getId());
            if (SubscriptionEntitlementService.isEffective(current, Instant.now())) return current;
            if (current != null) {
                current.setCurrentSubscription(false);
                current.setSubscriptionStatus(SubscriptionStatus.EXPIRED);
                subscriptions.flush();
            }
        }
        FamilySubscription s = new FamilySubscription();
        s.setUserAccount(user);
        s.setUserProfile(profile);
        s.setPlan(version.getPlan());
        s.setPlanVersion(version);
        s.setPlanCode(version.getPlan().getCode());
        s.setPlanName(version.getPlan().getName());
        s.setAmount(Money.exactAmount(version.getAmount()));
        s.setCurrency(version.getCurrency());
        s.setCheckoutRevision(user.getEntitlementRevision());
        s.setSource(source);
        s.setNote(note);
        s.setCurrentSubscription(free);
        s.setSubscriptionStatus(free ? SubscriptionStatus.ACTIVE : SubscriptionStatus.PAYMENT_PENDING);
        s.setPaymentStatus(free ? RevenuePaymentStatus.NOT_REQUIRED : RevenuePaymentStatus.PENDING);
        if (free) s.setStartAt(Instant.now());
        return subscriptions.save(s);
    }

    public FamilySubscription current(UUID userId) {
        FamilySubscription current = subscriptions.findFirstByUserAccountIdAndCurrentSubscriptionTrue(userId).orElse(null);
        if (current != null) entityManager.refresh(current);
        return current;
    }

    @Transactional
    public void recordManualOutcome(PaymentTransaction payment) {
        lockFamily(payment.getUserAccount().getId());
        FamilySubscription subscription = payment.getSubscription();
        if (payment.getPaymentMode() == PaymentMode.RAZORPAY)
            throw new IllegalArgumentException("Razorpay payments require gateway verification");
        if (payment.getPaymentStatus() == RevenuePaymentStatus.PAID) {
            payment.setPaidAt(Instant.now());
            activate(payment);
        } else if (payment.getPaymentStatus() == RevenuePaymentStatus.REFUNDED) {
            if (subscription.getPaymentStatus() != RevenuePaymentStatus.PAID)
                throw new IllegalArgumentException("Only a paid subscription can be refunded");
            subscription.setPaymentStatus(RevenuePaymentStatus.REFUNDED);
            subscription.setSubscriptionStatus(SubscriptionStatus.CANCELLED);
            subscription.setCurrentSubscription(false);
        } else if (payment.getPaymentStatus() == RevenuePaymentStatus.PENDING
                || payment.getPaymentStatus() == RevenuePaymentStatus.FAILED) {
            if (subscription.getSubscriptionStatus() != SubscriptionStatus.PAYMENT_PENDING
                    && subscription.getSubscriptionStatus() != SubscriptionStatus.PAYMENT_FAILED)
                throw new IllegalArgumentException("Cannot demote a settled subscription");
            subscription.setPaymentStatus(payment.getPaymentStatus());
            subscription.setSubscriptionStatus(payment.getPaymentStatus() == RevenuePaymentStatus.PENDING
                    ? SubscriptionStatus.PAYMENT_PENDING : SubscriptionStatus.PAYMENT_FAILED);
            subscription.setCurrentSubscription(false);
        } else {
            throw new IllegalArgumentException("Unsupported manual payment status");
        }
    }

    /** Caller holds the family lock and has independently verified full payment. */
    @Transactional
    public void activate(PaymentTransaction payment) {
        if (payment.getPaymentStatus() != RevenuePaymentStatus.PAID || payment.getPaidAt() == null
                || payment.getAmount().signum() <= 0)
            throw new IllegalArgumentException("Activation requires verified full payment");
        UserAccount user = lockFamily(payment.getUserAccount().getId());
        FamilySubscription target = payment.getSubscription();
        if (target.getPaymentStatus() == RevenuePaymentStatus.PAID)
            throw new IllegalArgumentException("Subscription is already paid");
        if (!target.getUserAccount().getId().equals(user.getId())
                || !target.getUserProfile().getId().equals(payment.getUserProfile().getId())
                || target.getAmount().compareTo(payment.getAmount()) != 0
                || !target.getCurrency().equals(payment.getCurrency()))
            throw new IllegalArgumentException("Payment does not match purchased subscription");
        if (target.getSubscriptionStatus() != SubscriptionStatus.PAYMENT_PENDING
                && target.getSubscriptionStatus() != SubscriptionStatus.PAYMENT_FAILED)
            throw new IllegalArgumentException("Subscription is not awaiting payment");
        target.setPaymentStatus(RevenuePaymentStatus.PAID);
        if (target.getCheckoutRevision() != user.getEntitlementRevision()) {
            target.setSubscriptionStatus(SubscriptionStatus.CANCELLED);
            target.setCurrentSubscription(false);
            payment.setPaymentNote("Verified payment for superseded checkout; retained for admin review; access unchanged");
            return;
        }
        FamilySubscription previous = current(user.getId());
        if (previous != null && !previous.getId().equals(target.getId())) {
            previous.setCurrentSubscription(false);
            previous.setSubscriptionStatus(SubscriptionStatus.CANCELLED);
            subscriptions.flush();
        }
        Instant activation = Instant.now();
        target.setSubscriptionStatus(SubscriptionStatus.ACTIVE);
        target.setCurrentSubscription(true);
        target.setStartAt(activation);
        Integer days = target.getPlanVersion().getDurationDays();
        target.setEndAt(days == null ? null : activation.plus(Duration.ofDays(days)));
        entityManager.createNativeQuery("UPDATE user_account SET entitlement_revision = entitlement_revision + 1 WHERE id = :id")
                .setParameter("id", user.getId()).executeUpdate();
        entityManager.refresh(user);
    }
}
