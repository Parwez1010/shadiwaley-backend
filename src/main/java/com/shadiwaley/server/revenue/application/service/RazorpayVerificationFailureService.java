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

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(UUID paymentId) {
        // Reload here so the failure commits independently of the verification transaction.
        PaymentTransaction payment = entityManager.find(PaymentTransaction.class, paymentId);
        if (payment == null) {
            throw new EntityNotFoundException("Payment not found");
        }
        if (payment.getPaymentStatus() == RevenuePaymentStatus.PAID) {
            return;
        }

        payment.setPaymentStatus(RevenuePaymentStatus.FAILED);
        payment.setPaymentNote("Razorpay signature verification failed");
        FamilySubscription subscription = payment.getSubscription();
        subscription.setPaymentStatus(RevenuePaymentStatus.FAILED);
        subscription.setSubscriptionStatus(SubscriptionStatus.PAYMENT_FAILED);
        // Dirty checking commits both entities before verification throws.
    }
}
