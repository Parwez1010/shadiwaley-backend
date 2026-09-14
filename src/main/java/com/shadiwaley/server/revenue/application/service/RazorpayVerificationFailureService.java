package com.shadiwaley.server.revenue.application.service;

import com.shadiwaley.server.revenue.domain.RevenuePaymentStatus;
import com.shadiwaley.server.revenue.infrastructure.entity.FamilySubscription;
import com.shadiwaley.server.revenue.infrastructure.entity.PaymentTransaction;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RazorpayVerificationFailureService {

    private final EntityManager entityManager;
    private final SubscriptionLifecycleService lifecycle;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(UUID paymentId) {
        // Reload here so the failure commits independently of the verification transaction.
        PaymentTransaction payment = entityManager.find(PaymentTransaction.class, paymentId);
        if (payment == null) {
            throw new EntityNotFoundException("Payment not found");
        }
        lifecycle.lockFamily(payment.getUserAccount().getId());
        entityManager.refresh(payment, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        if (payment.getPaymentStatus() != RevenuePaymentStatus.PENDING
                && payment.getPaymentStatus() != RevenuePaymentStatus.FAILED) {
            return;
        }

        FamilySubscription subscription = payment.getSubscription();
        if (subscription.getPaymentStatus() == RevenuePaymentStatus.PAID
                || subscription.getPaymentStatus() == RevenuePaymentStatus.REFUNDED) return;
        payment.setPaymentStatus(RevenuePaymentStatus.FAILED);
        payment.setPaymentNote("Razorpay signature verification failed");
        subscription.setPaymentStatus(RevenuePaymentStatus.FAILED);
        subscription.setSubscriptionStatus(SubscriptionStatus.PAYMENT_FAILED);
        subscription.setCurrentSubscription(false);
        // Dirty checking commits both entities before verification throws.
    }
}
