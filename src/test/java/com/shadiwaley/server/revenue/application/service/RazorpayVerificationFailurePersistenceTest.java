package com.shadiwaley.server.revenue.application.service;

import com.razorpay.*;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.revenue.domain.PaymentMode;
import com.shadiwaley.server.revenue.domain.RevenuePaymentStatus;
import com.shadiwaley.server.revenue.dto.request.VerifyRazorpayPaymentRequest;
import com.shadiwaley.server.revenue.infrastructure.entity.*;
import com.shadiwaley.server.revenue.infrastructure.razorpay.RazorpayProperties;
import com.shadiwaley.server.revenue.infrastructure.repository.*;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import com.shadiwaley.server.user.domain.UserSide;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.shadiwaley.server.revenue.dto.request.*;
import com.shadiwaley.server.revenue.domain.SubscriptionSource;
import com.shadiwaley.server.revenue.domain.BillingType;
import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import org.json.JSONObject;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.*;
import java.sql.DriverManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"}, showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = RazorpayVerificationFailurePersistenceTest.PersistenceConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RazorpayVerificationFailurePersistenceTest {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws Exception {
        String url = System.getProperty("subscription.test.jdbc");
        if (url == null) {
            registry.add("spring.datasource.url", () -> "jdbc:h2:mem:subscription;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
            registry.add("spring.datasource.username", () -> "sa");
            registry.add("spring.datasource.password", () -> "");
            registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        } else {
            String schema = "service_test_" + UUID.randomUUID().toString().replace("-", "");
            try (var c = DriverManager.getConnection(url, "subscription_test", ""); var st = c.createStatement()) {
                st.execute("CREATE SCHEMA " + schema);
            }
            registry.add("spring.datasource.url", () -> url + "?currentSchema=" + schema);
            registry.add("spring.datasource.username", () -> "subscription_test");
            registry.add("spring.datasource.password", () -> "");
            registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        }
    }
    @TestConfiguration
    @EnableJpaRepositories(basePackageClasses = {PaymentTransactionRepository.class, UserAccountRepository.class, UserProfileRepository.class},
            includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = {PaymentTransactionRepository.class, FamilySubscriptionRepository.class,
                            RevenuePlanRepository.class, RevenuePlanVersionRepository.class,
                            UserAccountRepository.class, UserProfileRepository.class}))
    @Import({RazorpayPaymentService.class, RazorpayVerificationFailureService.class,
            SubscriptionLifecycleService.class, SubscriptionEntitlementService.class,
            PlanPricingService.class, RevenueService.class, RevenueOnboardingService.class})    static class PersistenceConfig {
        @Bean
        PersistenceManagedTypes persistenceManagedTypes() {
            return PersistenceManagedTypes.of(PaymentTransaction.class.getName(), FamilySubscription.class.getName(),
                    RevenuePlan.class.getName(), RevenuePlanVersion.class.getName(), UserAccount.class.getName(), UserProfile.class.getName(),
                    EmployeeAccount.class.getName());
        }
    }

    @Autowired RazorpayPaymentService service;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;
    @SpyBean PaymentTransactionRepository payments;
    @MockBean RazorpayClient razorpayClient;
    @MockBean RazorpayProperties properties;
    @Autowired UserAccountRepository users;
    @Autowired UserProfileRepository profiles;
    @Autowired RevenuePlanRepository plans;
    @Autowired SubscriptionLifecycleService lifecycle;
    @Autowired SubscriptionEntitlementService entitlements;
    @Autowired PlanPricingService pricing;
    @Autowired RevenueService revenue;
    @Autowired RevenueOnboardingService onboarding;
    @MockBean AuditLogService audit;
    @MockBean ParentProfileRepository parents;
    private UUID profileId;
    private UUID versionId;
    private UUID subscriptionId;
    @MockBean RevenuePermissionService permissions;
    private UUID paymentId;
    private UUID userId;
    private TransactionTemplate transactions;

    @BeforeEach
    void seedPayment() throws Exception {
        razorpayClient.payments = mock(PaymentClient.class);
        razorpayClient.orders = mock(OrderClient.class);
        when(razorpayClient.payments.fetch("pay_test")).thenReturn(gateway("captured", 10000, "INR", "order_test", "pay_test"));
        transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            if (System.getProperty("subscription.test.jdbc") != null) {
                entityManager.createNativeQuery("CREATE UNIQUE INDEX IF NOT EXISTS uq_family_subscription_current_user ON family_subscription(user_account_id) WHERE current_subscription").executeUpdate();
                entityManager.createNativeQuery("CREATE UNIQUE INDEX IF NOT EXISTS uq_payment_gateway_order ON payment_transaction(gateway_provider,gateway_order_id) WHERE gateway_order_id IS NOT NULL").executeUpdate();
                entityManager.createNativeQuery("CREATE UNIQUE INDEX IF NOT EXISTS uq_payment_gateway_payment ON payment_transaction(gateway_provider,gateway_payment_id) WHERE gateway_payment_id IS NOT NULL").executeUpdate();
            }
            entityManager.createQuery("delete from PaymentTransaction").executeUpdate();
            entityManager.createQuery("delete from FamilySubscription").executeUpdate();
            UserAccount user = new UserAccount();
            user.setPhone(UUID.randomUUID().toString().substring(0, 15));
            user.setSide(UserSide.BOY);
            entityManager.persist(user);
            userId = user.getId();
            UserProfile profile = new UserProfile();
            profile.setUserAccount(user);
            entityManager.persist(profile);
            profileId = profile.getId();
            RevenuePlan plan = new RevenuePlan();
            plan.setCode(UUID.randomUUID().toString());
            plan.setName("Test plan");
            plan.setDurationDays(30);
            plan.setPrice(new BigDecimal("100.00"));
            plan.setActive(true);
            entityManager.persist(plan);
            RevenuePlanVersion version = new RevenuePlanVersion();
            org.springframework.beans.BeanUtils.copyProperties(plan, version, "id", "createdAt");
            version.setPlan(plan);
            version.setVersionNumber(1);
            version.setAmount(new BigDecimal("100.00"));
            version.setChangeReason("Test fixture");
            entityManager.persist(version);
            plan.setCurrentVersion(version);
            versionId = version.getId();
            FamilySubscription subscription = new FamilySubscription();
            subscription.setUserAccount(user);
            subscription.setUserProfile(profile);
            subscription.setPlan(plan);
            subscription.setPlanVersion(version);
            subscription.setAmount(version.getAmount());
            subscription.setPlanCode(plan.getCode());
            subscription.setPlanName(plan.getName());
            subscription.setPaymentStatus(RevenuePaymentStatus.PENDING);
            subscription.setSubscriptionStatus(SubscriptionStatus.PAYMENT_PENDING);
            entityManager.persist(subscription);
            subscriptionId = subscription.getId();
            PaymentTransaction payment = new PaymentTransaction();
            payment.setUserAccount(user);
            payment.setUserProfile(profile);
            payment.setSubscription(subscription);
            payment.setPlanCode(plan.getCode());
            payment.setPlanName(plan.getName());
            payment.setAmount(version.getAmount());
            payment.setGatewayProvider("RAZORPAY");
            payment.setPaymentMode(PaymentMode.RAZORPAY);
            payment.setPaymentStatus(RevenuePaymentStatus.PENDING);
            payment.setGatewayOrderId("order_test");
            entityManager.persist(payment);
            paymentId = payment.getId();
        });
        when(properties.getKeySecret()).thenReturn("test-secret");
        authenticate(userId);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void invalidSignatureCommitsBothFailureStates(boolean admin) {
        assertThatThrownBy(() -> verify(admin, request("invalid")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid Razorpay payment signature");
        assertState(RevenuePaymentStatus.FAILED, SubscriptionStatus.PAYMENT_FAILED);
        transactions.executeWithoutResult(status -> {
            PaymentTransaction payment = entityManager.find(PaymentTransaction.class, paymentId);
            assertThat(payment.getPaymentNote()).isEqualTo("Razorpay signature verification failed");
            assertThat(payment.getPaidAt()).isNull();
            assertThat(payment.getGatewayPaymentId()).isNull();
            assertThat(payment.getGatewaySignature()).isNull();
            assertThat(payment.getSubscription().isCurrentSubscription()).isFalse();
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void wrongOrderDoesNotRecordFailure(boolean admin) {
        VerifyRazorpayPaymentRequest request = request("invalid");
        request.setRazorpayOrderId("other_order");
        assertThatThrownBy(() -> verify(admin, request)).hasMessage("Invalid Razorpay order id");
        assertState(RevenuePaymentStatus.PENDING, SubscriptionStatus.PAYMENT_PENDING);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void unauthorizedVerificationDoesNotRecordFailure(boolean admin) {
        if (admin) {
            doThrow(new IllegalArgumentException("Forbidden")).when(permissions).assertCanManageFamily(userId);
        } else {
            authenticate(UUID.randomUUID());
        }
        assertThatThrownBy(() -> verify(admin, request("invalid")))
                .hasMessage(admin ? "Forbidden" : "You cannot verify another user's payment");
        assertState(RevenuePaymentStatus.PENDING, SubscriptionStatus.PAYMENT_PENDING);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void successfulRetryAndPaidIdempotencyArePreserved(boolean admin) throws Exception {
        assertThatThrownBy(() -> verify(admin, request("invalid"))).isInstanceOf(IllegalArgumentException.class);
        verify(admin, request(validSignature()));
        assertState(RevenuePaymentStatus.PAID, SubscriptionStatus.ACTIVE);
        transactions.executeWithoutResult(status -> {
            PaymentTransaction payment = entityManager.find(PaymentTransaction.class, paymentId);
            assertThat(payment.getGatewayPaymentId()).isEqualTo("pay_test");
            assertThat(payment.getPaymentReference()).isEqualTo("pay_test");
            assertThat(payment.getPaidAt()).isNotNull();
            assertThat(payment.getSubscription().getEndAt()).isAfter(payment.getSubscription().getStartAt());
        });
        verify(admin, request("invalid"));
        assertState(RevenuePaymentStatus.PAID, SubscriptionStatus.ACTIVE);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void unrelatedFailureStillRollsBackSuccessWrites(boolean admin) throws Exception {
        doThrow(new IllegalArgumentException("Save failed")).when(payments).save(any(PaymentTransaction.class));
        VerifyRazorpayPaymentRequest request = request(validSignature());
        assertThatThrownBy(() -> verify(admin, request)).hasMessage("Save failed");
        assertState(RevenuePaymentStatus.PENDING, SubscriptionStatus.PAYMENT_PENDING);
        transactions.executeWithoutResult(status -> {
            PaymentTransaction payment = entityManager.find(PaymentTransaction.class, paymentId);
            assertThat(payment.getPaidAt()).isNull();
            assertThat(payment.getSubscription().getStartAt()).isNull();
        });
    }

    private void assertState(RevenuePaymentStatus paymentStatus, SubscriptionStatus subscriptionStatus) {
        // A fresh transaction reads committed database state after verification has exited.
        transactions.executeWithoutResult(status -> {
            PaymentTransaction payment = entityManager.find(PaymentTransaction.class, paymentId);
            assertThat(payment.getPaymentStatus()).isEqualTo(paymentStatus);
            assertThat(payment.getSubscription().getPaymentStatus()).isEqualTo(paymentStatus);
            assertThat(payment.getSubscription().getSubscriptionStatus()).isEqualTo(subscriptionStatus);
        });
    }

    private void verify(boolean admin, VerifyRazorpayPaymentRequest request) {
        var response = admin ? service.verifyAdminPayment(request) : service.verifyPayment(request);
        assertThat(response.getPaymentId()).isEqualTo(paymentId);
        assertThat(response.getPaymentStatus()).isEqualTo(RevenuePaymentStatus.PAID);
        assertThat(response.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    private void authenticate(UUID id) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(id.toString(), null));
    }

    private VerifyRazorpayPaymentRequest request(String signature) {
        VerifyRazorpayPaymentRequest request = new VerifyRazorpayPaymentRequest();
        request.setPaymentId(paymentId);
        request.setRazorpayOrderId("order_test");
        request.setRazorpayPaymentId("pay_test");
        request.setRazorpaySignature(signature);
        return request;
    }

    private String validSignature() throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal("order_test|pay_test".getBytes(StandardCharsets.UTF_8)));
    }

    private Payment gateway(String status, long amount, String currency, String order, String id) throws Exception {
        return new Payment(new JSONObject().put("id", id).put("order_id", order)
                .put("amount", amount).put("currency", currency).put("status", status));
    }

    private UUID ensureFree() {
        return transactions.execute(status -> {
            var plan = plans.findByCode("FREE_ONBOARDING").orElseGet(() -> {
                RevenuePlan p = new RevenuePlan();
                p.setCode("FREE_ONBOARDING");
                p.setName("Free onboarding");
                p.setActive(true);
                entityManager.persist(p);
                RevenuePlanVersion v = new RevenuePlanVersion();
                org.springframework.beans.BeanUtils.copyProperties(p, v, "id", "createdAt");
                v.setPlan(p);
                v.setVersionNumber(1);
                v.setAmount(BigDecimal.ZERO);
                v.setChangeReason("Free fixture");
                entityManager.persist(v);
                p.setCurrentVersion(v);
                return p;
            });
            return lifecycle.create(users.findById(userId).orElseThrow(), profiles.findById(profileId).orElseThrow(),
                    plan.getCurrentVersion(), SubscriptionSource.FAMILY_ONBOARDING, "Free").getId();
        });
    }

    @Test
    void freeIsPersistedActiveWithoutPaymentAndRepeatedProvisioningIsIdempotent() {
        UUID free = ensureFree();
        assertThat(ensureFree()).isEqualTo(free);
        transactions.executeWithoutResult(status -> {
            var current = entitlements.current(userId);
            assertThat(current.getId()).isEqualTo(free);
            assertThat(current.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
            assertThat(current.getPaymentStatus()).isEqualTo(RevenuePaymentStatus.NOT_REQUIRED);
            assertThat(entityManager.createQuery("select count(p) from PaymentTransaction p where p.subscription.id = :id", Long.class)
                    .setParameter("id", free).getSingleResult()).isZero();
        });
    }

    @Test
    void registrationCanProvisionFreeInTheTransactionCreatingTheFamily() {
        ensureFree();
        UUID freshUser = transactions.execute(status -> {
            UserAccount user = new UserAccount();
            user.setPhone(UUID.randomUUID().toString().substring(0, 15));
            user.setSide(UserSide.GIRL);
            entityManager.persist(user);
            UserProfile profile = new UserProfile();
            profile.setUserAccount(user);
            entityManager.persist(profile);
            var free = lifecycle.provisionFree(profile);
            assertThat(free.getPaymentStatus()).isEqualTo(RevenuePaymentStatus.NOT_REQUIRED);
            return user.getId();
        });
        transactions.executeWithoutResult(status -> assertThat(entitlements.current(freshUser).getPlanCode()).isEqualTo("FREE_ONBOARDING"));
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void checkoutStaysPendingAndLeavesFreeAccessUnchanged(boolean admin) throws Exception {
        UUID free = ensureFree();
        when(razorpayClient.orders.create(any())).thenAnswer(invocation -> {
            JSONObject order = invocation.getArgument(0);
            assertThat(order.getLong("amount")).isEqualTo(10000);
            assertThat(order.getString("currency")).isEqualTo("INR");
            UUID receipt = UUID.fromString(order.getString("receipt"));
            // The pending purchase is already committed when the external API runs.
            transactions.executeWithoutResult(status -> {
                assertThat(entitlements.current(userId).getId()).isEqualTo(free);
                var payment = payments.findById(receipt).orElseThrow();
                assertThat(payment.getSubscription().isCurrentSubscription()).isFalse();
                assertThat(payment.getSubscription().getSubscriptionStatus()).isEqualTo(SubscriptionStatus.PAYMENT_PENDING);
                assertThat(payment.getSubscription().getStartAt()).isNull();
            });
            return new Order(new JSONObject().put("id", "new_order"));
        });
        String code = transactions.execute(status -> entityManager.find(RevenuePlanVersion.class, versionId).getPlan().getCode());
        var customer = new CreateRazorpayOrderRequest();
        customer.setPlanCode(code);
        customer.setPlanVersionId(versionId);
        var staff = new AdminCreateRazorpayOrderRequest();
        staff.setUserId(userId); staff.setProfileId(profileId); staff.setPlanCode(code); staff.setPlanVersionId(versionId);
        var response = admin ? service.createAdminOrder(staff) : service.createOrder(customer);
        assertThat(response.getPlanVersionId()).isEqualTo(versionId);
        transactions.executeWithoutResult(status -> assertThat(entitlements.current(userId).getId()).isEqualTo(free));
    }

    @Test
    void gatewayOrderFailureLeavesDurablePendingPurchaseAndExistingAccess() throws Exception {
        UUID free = ensureFree();
        when(razorpayClient.orders.create(any())).thenThrow(new RazorpayException("timeout"));
        var request = new CreateRazorpayOrderRequest();
        request.setPlanCode(transactions.execute(status -> entityManager.find(RevenuePlanVersion.class, versionId).getPlan().getCode()));
        assertThatThrownBy(() -> service.createOrder(request)).hasMessage("timeout");
        transactions.executeWithoutResult(status -> {
            assertThat(entitlements.current(userId).getId()).isEqualTo(free);
            assertThat(entityManager.createQuery("select count(p) from PaymentTransaction p where p.gatewayOrderId is null", Long.class)
                    .getSingleResult()).isEqualTo(1);
        });
    }

    @Test
    void capturedPaymentReplacesFreeAtomicallyAndFreeCannotDowngradeIt() throws Exception {
        UUID free = ensureFree();
        verify(false, request(validSignature()));
        assertThat(ensureFree()).isEqualTo(subscriptionId);
        transactions.executeWithoutResult(status -> {
            assertThat(entitlements.current(userId).getId()).isEqualTo(subscriptionId);
            assertThat(entityManager.find(FamilySubscription.class, free).isCurrentSubscription()).isFalse();
            assertThat(entityManager.find(FamilySubscription.class, free).getSubscriptionStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
            assertThat(entityManager.find(UserAccount.class, userId).getEntitlementRevision()).isEqualTo(1);
        });
    }

    @Test
    void failedActivationRollsBackPreviousAccessAndPayment() throws Exception {
        UUID free = ensureFree();
        doThrow(new IllegalStateException("write failed")).when(payments).save(any());
        assertThatThrownBy(() -> service.verifyPayment(request(validSignature()))).hasMessage("write failed");
        transactions.executeWithoutResult(status -> {
            assertThat(entitlements.current(userId).getId()).isEqualTo(free);
            assertThat(entityManager.find(UserAccount.class, userId).getEntitlementRevision()).isZero();
        });
        assertState(RevenuePaymentStatus.PENDING, SubscriptionStatus.PAYMENT_PENDING);
    }

    @Test
    void authorizedUncapturedAndMismatchedPaymentsNeverActivate() throws Exception {
        UUID free = ensureFree();
        for (Payment gateway : java.util.List.of(gateway("authorized", 10000, "INR", "order_test", "pay_test"),
                gateway("captured", 9999, "INR", "order_test", "pay_test"),
                gateway("captured", 10000, "USD", "order_test", "pay_test"),
                gateway("captured", 10000, "INR", "wrong", "pay_test"))) {
            when(razorpayClient.payments.fetch("pay_test")).thenReturn(gateway);
            assertThatThrownBy(() -> service.verifyPayment(request(validSignature()))).isInstanceOf(IllegalArgumentException.class);
            assertState(RevenuePaymentStatus.PENDING, SubscriptionStatus.PAYMENT_PENDING);
        }
        transactions.executeWithoutResult(status -> assertThat(entitlements.current(userId).getId()).isEqualTo(free));
    }

    private UUID secondPending() {
        return transactions.execute(status -> lifecycle.create(users.findById(userId).orElseThrow(),
                profiles.findById(profileId).orElseThrow(), entityManager.find(RevenuePlanVersion.class, versionId),
                SubscriptionSource.ADMIN_MANUAL, "Second purchase").getId());
    }

    private ManualPaymentRequest manual(UUID id) {
        ManualPaymentRequest request = new ManualPaymentRequest();
        request.setUserId(userId); request.setProfileId(profileId); request.setSubscriptionId(id);
        request.setAmount(new BigDecimal("100.00")); request.setPaymentMode(PaymentMode.CASH);
        request.setPaymentStatus(RevenuePaymentStatus.PAID);
        return request;
    }

    @Test
    void olderCheckoutCannotReplaceNewerActivatedPurchaseAndReplayCannotReactivateIt() throws Exception {
        UUID newer = secondPending();
        revenue.recordManualPayment(manual(newer));
        var response = service.verifyPayment(request(validSignature()));
        assertThat(response.getPaymentStatus()).isEqualTo(RevenuePaymentStatus.PAID);
        assertThat(response.getSubscriptionStatus()).isEqualTo(SubscriptionStatus.CANCELLED);
        service.verifyPayment(request(validSignature()));
        transactions.executeWithoutResult(status -> {
            assertThat(entitlements.current(userId).getId()).isEqualTo(newer);
            var stale = payments.findById(paymentId).orElseThrow();
            assertThat(stale.getPaymentNote()).contains("superseded");
            assertThat(stale.getSubscription().getStartAt()).isNull();
        });
    }

    @Test
    void manualPaymentRequiresExactAmountAndCannotDemotePaidAccess() {
        var underpaid = manual(subscriptionId);
        underpaid.setAmount(new BigDecimal("99.99"));
        assertThatThrownBy(() -> revenue.recordManualPayment(underpaid)).hasMessageContaining("full amount");
        var mismatched = manual(subscriptionId);
        mismatched.setProfileId(UUID.randomUUID());
        assertThatThrownBy(() -> revenue.recordManualPayment(mismatched)).isInstanceOf(RuntimeException.class);
        revenue.recordManualPayment(manual(subscriptionId));
        var pending = manual(subscriptionId); pending.setPaymentStatus(RevenuePaymentStatus.PENDING);
        assertThatThrownBy(() -> revenue.recordManualPayment(pending)).hasMessageContaining("Cannot demote");
        transactions.executeWithoutResult(status -> assertThat(entitlements.current(userId).getId()).isEqualTo(subscriptionId));
    }

    @Test
    void twoConcurrentPaidPurchasesKeepOneCurrentAndRecordStalePayment() throws Exception {
        UUID second = secondPending();
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> { start.await(10, TimeUnit.SECONDS); return revenue.recordManualPayment(manual(subscriptionId)); });
            var other = executor.submit(() -> { start.await(10, TimeUnit.SECONDS); return revenue.recordManualPayment(manual(second)); });
            var results = java.util.List.of(first.get(20, TimeUnit.SECONDS), other.get(20, TimeUnit.SECONDS));
            assertThat(results).extracting(r -> r.getSubscriptionStatus()).containsExactlyInAnyOrder(SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCELLED);
        }
        transactions.executeWithoutResult(status -> {
            assertThat(entityManager.createQuery("select count(s) from FamilySubscription s where s.userAccount.id = :id and s.currentSubscription = true", Long.class)
                    .setParameter("id", userId).getSingleResult()).isEqualTo(1);
            assertThat(entityManager.find(UserAccount.class, userId).getEntitlementRevision()).isEqualTo(1);
        });
    }

    @Test
    void publicationPreservesAcceptedAmountDurationAndFeatures() throws Exception {
        EmployeeAccount actor = new EmployeeAccount(); actor.setId(UUID.randomUUID());
        when(permissions.getCurrentEmployeeOrNull()).thenReturn(actor);
        String code = transactions.execute(status -> entityManager.find(RevenuePlanVersion.class, versionId).getPlan().getCode());
        var published = pricing.publish(code, new PublishPriceRequest(versionId, new BigDecimal("123.45"), "INR", "New price"));
        assertThat(published.versionNumber()).isEqualTo(2);
        assertThat(published.amount()).isEqualByComparingTo("123.45");
        assertThat(published.durationDays()).isEqualTo(30);
        assertThatThrownBy(() -> pricing.publish(code, new PublishPriceRequest(versionId, new BigDecimal("150.00"), "INR", "Stale admin")))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> pricing.acceptedVersion(code, versionId))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verify(false, request(validSignature()));
        transactions.executeWithoutResult(status -> {
            var current = entitlements.current(userId);
            assertThat(current.getAmount()).isEqualByComparingTo("100.00");
            assertThat(current.getPlanVersion().getId()).isEqualTo(versionId);
            assertThat(java.time.Duration.between(current.getStartAt(), current.getEndAt()).toDays()).isEqualTo(30);
            assertThat(plans.findByCode(code).orElseThrow().getCurrentVersion().getAmount()).isEqualByComparingTo("123.45");
        });
    }
}
