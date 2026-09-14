package com.shadiwaley.server.revenue.application.service;

import com.razorpay.*;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.revenue.domain.*;
import com.shadiwaley.server.revenue.dto.request.*;
import com.shadiwaley.server.revenue.dto.response.*;
import com.shadiwaley.server.revenue.infrastructure.entity.*;
import com.shadiwaley.server.revenue.infrastructure.razorpay.RazorpayProperties;
import com.shadiwaley.server.revenue.infrastructure.repository.PaymentTransactionRepository;
import com.shadiwaley.server.security.AuthUser;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.json.JSONObject;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class RazorpayPaymentService {
    private final RazorpayClient razorpayClient;
    private final RazorpayProperties razorpayProperties;
    private final UserProfileRepository profiles;
    private final PaymentTransactionRepository payments;
    private final RevenuePermissionService revenuePermissionService;
    private final RazorpayVerificationFailureService verificationFailureService;
    private final PlanPricingService pricing;
    private final SubscriptionLifecycleService lifecycle;
    private final PlatformTransactionManager transactionManager;
    private final EntityManager entityManager;

    public RazorpayOrderResponse createOrder(CreateRazorpayOrderRequest request) throws Exception {
        return createOrder(AuthUser.getCurrentUserId(), null, request.getPlanCode(), request.getPlanVersionId(), null, false);
    }

    public RazorpayOrderResponse createAdminOrder(AdminCreateRazorpayOrderRequest request) throws Exception {
        revenuePermissionService.assertCanManageFamily(request.getUserId());
        return createOrder(request.getUserId(), request.getProfileId(), request.getPlanCode(),
                request.getPlanVersionId(), request.getNote(), true);
    }

    private RazorpayOrderResponse createOrder(UUID userId, UUID profileId, String code, UUID versionId,
                                              String note, boolean admin) throws Exception {
        // Persist correlation before contacting the gateway. A timeout leaves no entitlement changes.
        Pending pending = tx().execute(status -> {
            var user = lifecycle.lockFamily(userId);
            var profile = (profileId == null ? profiles.findByUserAccountId(userId) : profiles.findById(profileId))
                    .orElseThrow(() -> new EntityNotFoundException("User profile not found"));
            RevenuePlanVersion version = pricing.acceptedVersion(code, versionId);
            if (version.getAmount().signum() <= 0) throw new IllegalArgumentException("Razorpay requires a paid plan");
            Money.paise(version.getAmount(), version.getCurrency());
            FamilySubscription s = lifecycle.create(user, profile, version,
                    admin ? SubscriptionSource.PAYMENT_PANEL : SubscriptionSource.FAMILY_ONBOARDING, note);
            PaymentTransaction p = new PaymentTransaction();
            p.setSubscription(s);
            p.setUserAccount(user);
            p.setUserProfile(profile);
            p.setPlanCode(s.getPlanCode());
            p.setPlanName(s.getPlanName());
            p.setAmount(s.getAmount());
            p.setCurrency(s.getCurrency());
            p.setPaymentMode(PaymentMode.RAZORPAY);
            p.setPaymentStatus(RevenuePaymentStatus.PENDING);
            p.setGatewayProvider("RAZORPAY");
            p.setPaymentNote("Razorpay order requested");
            if (admin) {
                var employee = revenuePermissionService.getCurrentEmployeeOrNull();
                if (employee != null) {
                    s.setAssignedByEmployee(employee);
                    s.setAssignedByName(employee.getFullName());
                    p.setReceivedByEmployee(employee);
                    p.setReceivedByName(employee.getFullName());
                }
            }
            payments.save(p);
            return new Pending(p.getId(), s.getId(), version.getId(), p.getAmount(), p.getCurrency(), code, p.getPlanName());
        });
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", Money.paise(pending.amount(), pending.currency()));
        orderRequest.put("currency", pending.currency());
        orderRequest.put("receipt", pending.paymentId().toString());
        orderRequest.put("notes", new JSONObject().put("paymentId", pending.paymentId().toString())
                .put("subscriptionId", pending.subscriptionId().toString()).put("userId", userId.toString()));
        Order order = razorpayClient.orders.create(orderRequest);
        String orderId = order.get("id");
        tx().executeWithoutResult(status -> {
            lifecycle.lockFamily(userId);
            PaymentTransaction p = entityManager.find(PaymentTransaction.class, pending.paymentId(), LockModeType.PESSIMISTIC_WRITE);
            p.setGatewayOrderId(orderId);
            p.setPaymentNote("Razorpay order created");
        });
        return RazorpayOrderResponse.builder().subscriptionId(pending.subscriptionId()).paymentId(pending.paymentId())
                .planVersionId(pending.versionId()).razorpayOrderId(orderId).razorpayKey(razorpayProperties.getKeyId())
                .amount(pending.amount()).currency(pending.currency()).planCode(code).planName(pending.name()).build();
    }

    public RazorpayPaymentVerifyResponse verifyAdminPayment(VerifyRazorpayPaymentRequest request) {
        return verify(request, true);
    }
    public RazorpayPaymentVerifyResponse verifyPayment(VerifyRazorpayPaymentRequest request) {
        return verify(request, false);
    }

    private RazorpayPaymentVerifyResponse verify(VerifyRazorpayPaymentRequest request, boolean admin) {
        Verification identity = tx().execute(status -> {
            PaymentTransaction p = payments.findById(request.getPaymentId())
                    .orElseThrow(() -> new EntityNotFoundException("Payment not found"));
            UUID userId = p.getUserAccount().getId();
            if (admin) revenuePermissionService.assertCanManageFamily(userId);
            else if (!userId.equals(AuthUser.getCurrentUserId()))
                throw new IllegalArgumentException("You cannot verify another user's payment");
            validateIdentity(p, request);
            return new Verification(userId, p.getAmount(), p.getCurrency(),
                    p.getPaymentStatus() == RevenuePaymentStatus.PAID ? response(p) : null);
        });
        if (identity.paidResponse() != null) return identity.paidResponse();
        if (!verifySignature(request)) {
            // No outer transaction/locks: independent failure recording cannot deadlock activation.
            verificationFailureService.recordFailure(request.getPaymentId());
            throw new IllegalArgumentException("Invalid Razorpay payment signature");
        }
        Payment gateway;
        try {
            gateway = razorpayClient.payments.fetch(request.getRazorpayPaymentId());
        } catch (RazorpayException ex) {
            throw new IllegalStateException("Payment verification unavailable; retry verification", ex);
        }
        if (!request.getRazorpayPaymentId().equals(gateway.get("id"))
                || !request.getRazorpayOrderId().equals(gateway.get("order_id"))
                || !identity.currency().equals(gateway.get("currency"))
                || new BigDecimal(gateway.get("amount").toString()).longValueExact()
                    != Money.paise(identity.amount(), identity.currency()))
            throw new IllegalArgumentException("Gateway payment does not match checkout");
        if (!"captured".equals(gateway.get("status")))
            throw new IllegalArgumentException("Payment is not captured; retry verification after capture");
        return tx().execute(status -> {
            lifecycle.lockFamily(identity.userId());
            PaymentTransaction p = entityManager.find(PaymentTransaction.class, request.getPaymentId(), LockModeType.PESSIMISTIC_WRITE);
            entityManager.refresh(p, LockModeType.PESSIMISTIC_WRITE);
            validateIdentity(p, request);
            if (p.getPaymentStatus() == RevenuePaymentStatus.PAID) return response(p);
            if (p.getPaymentStatus() != RevenuePaymentStatus.PENDING && p.getPaymentStatus() != RevenuePaymentStatus.FAILED)
                throw new IllegalArgumentException("Payment is no longer awaiting verification");
            p.setGatewayPaymentId(request.getRazorpayPaymentId());
            p.setGatewaySignature(request.getRazorpaySignature());
            p.setPaymentStatus(RevenuePaymentStatus.PAID);
            p.setPaidAt(Instant.now());
            p.setPaymentReference(request.getRazorpayPaymentId());
            p.setPaymentNote("Razorpay payment verified successfully");
            lifecycle.activate(p);
            payments.save(p);
            return response(p);
        });
    }

    private void validateIdentity(PaymentTransaction p, VerifyRazorpayPaymentRequest request) {
        if (!"RAZORPAY".equals(p.getGatewayProvider()) || p.getPaymentMode() != PaymentMode.RAZORPAY)
            throw new IllegalArgumentException("Not a Razorpay payment");
        if (p.getGatewayOrderId() == null || !p.getGatewayOrderId().equals(request.getRazorpayOrderId()))
            throw new IllegalArgumentException("Invalid Razorpay order id");
        if (p.getGatewayPaymentId() != null && !p.getGatewayPaymentId().equals(request.getRazorpayPaymentId()))
            throw new IllegalArgumentException("Invalid Razorpay payment id");
    }
    private boolean verifySignature(VerifyRazorpayPaymentRequest request) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(razorpayProperties.getKeySecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal((request.getRazorpayOrderId() + "|" + request.getRazorpayPaymentId())
                    .getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(expected, HexFormat.of().parseHex(request.getRazorpaySignature()));
        } catch (Exception ex) { return false; }
    }
    private TransactionTemplate tx() { return new TransactionTemplate(transactionManager); }
    private RazorpayPaymentVerifyResponse response(PaymentTransaction p) {
        return RazorpayPaymentVerifyResponse.builder().subscriptionId(p.getSubscription().getId()).paymentId(p.getId())
                .paymentStatus(p.getPaymentStatus()).subscriptionStatus(p.getSubscription().getSubscriptionStatus()).build();
    }
    private record Pending(UUID paymentId, UUID subscriptionId, UUID versionId, BigDecimal amount, String currency, String code, String name) { }
    private record Verification(UUID userId, BigDecimal amount, String currency, RazorpayPaymentVerifyResponse paidResponse) { }
}
