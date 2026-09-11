package com.shadiwaley.server.revenue.application.service;

import com.razorpay.RazorpayClient;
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
@ContextConfiguration(classes = RazorpayVerificationFailurePersistenceTest.PersistenceConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RazorpayVerificationFailurePersistenceTest {
    @TestConfiguration
    @EnableJpaRepositories(basePackageClasses = PaymentTransactionRepository.class,
            includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = {PaymentTransactionRepository.class, FamilySubscriptionRepository.class}),
            excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = RevenuePlanRepository.class))
    @Import({RazorpayPaymentService.class, RazorpayVerificationFailureService.class})
    static class PersistenceConfig {
        @Bean
        PersistenceManagedTypes persistenceManagedTypes() {
            return PersistenceManagedTypes.of(PaymentTransaction.class.getName(), FamilySubscription.class.getName(),
                    RevenuePlan.class.getName(), UserAccount.class.getName(), UserProfile.class.getName(),
                    EmployeeAccount.class.getName());
        }
    }

    @Autowired RazorpayPaymentService service;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;
    @SpyBean PaymentTransactionRepository payments;
    @MockBean RazorpayClient razorpayClient;
    @MockBean RazorpayProperties properties;
    @MockBean UserAccountRepository users;
    @MockBean UserProfileRepository profiles;
    @MockBean RevenuePlanRepository plans;
    @MockBean RevenuePermissionService permissions;
    private UUID paymentId;
    private UUID userId;
    private TransactionTemplate transactions;

    @BeforeEach
    void seedPayment() {
        transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            UserAccount user = new UserAccount();
            user.setPhone(UUID.randomUUID().toString().substring(0, 15));
            user.setSide(UserSide.BOY);
            entityManager.persist(user);
            userId = user.getId();
            UserProfile profile = new UserProfile();
            profile.setUserAccount(user);
            entityManager.persist(profile);
            RevenuePlan plan = new RevenuePlan();
            plan.setCode(UUID.randomUUID().toString());
            plan.setName("Test plan");
            plan.setDurationDays(30);
            entityManager.persist(plan);
            FamilySubscription subscription = new FamilySubscription();
            subscription.setUserAccount(user);
            subscription.setUserProfile(profile);
            subscription.setPlan(plan);
            subscription.setPlanCode(plan.getCode());
            subscription.setPlanName(plan.getName());
            subscription.setPaymentStatus(RevenuePaymentStatus.PENDING);
            subscription.setSubscriptionStatus(SubscriptionStatus.PAYMENT_PENDING);
            entityManager.persist(subscription);
            PaymentTransaction payment = new PaymentTransaction();
            payment.setUserAccount(user);
            payment.setUserProfile(profile);
            payment.setSubscription(subscription);
            payment.setPlanCode(plan.getCode());
            payment.setPlanName(plan.getName());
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
            assertThat(payment.getSubscription().isCurrentSubscription()).isTrue();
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
}
