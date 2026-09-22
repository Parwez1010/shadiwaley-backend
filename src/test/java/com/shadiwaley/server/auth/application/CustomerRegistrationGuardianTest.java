package com.shadiwaley.server.auth.application;

import com.shadiwaley.server.auth.dto.request.OtpInitiateRequest;
import com.shadiwaley.server.auth.dto.request.OtpVerifyRequest;
import com.shadiwaley.server.auth.infrastructure.entity.OtpSession;
import com.shadiwaley.server.auth.infrastructure.repository.OtpSessionRepository;
import com.shadiwaley.server.autopilot.infrastructure.repository.AutopilotPreferenceRepository;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.preferences.infrastructure.repository.UserPreferencesRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.revenue.application.service.SubscriptionLifecycleService;
import com.shadiwaley.server.security.JwtService;
import com.shadiwaley.server.user.domain.UserSide;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerRegistrationGuardianTest {

    @Mock OtpSessionRepository sessions;
    @Mock UserAccountRepository users;
    @Mock UserProfileRepository profiles;
    @Mock ParentProfileRepository parents;
    @Mock UserPreferencesRepository preferences;
    @Mock AutopilotPreferenceRepository autopilot;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock OtpFailureService otpFailureService;
    @Mock SubscriptionLifecycleService subscriptionLifecycle;
    @InjectMocks AuthService service;

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(service, "otpExpiryMinutes", 5L);
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        ReflectionTestUtils.setField(service, "resendCooldownSeconds", 30L);
        ReflectionTestUtils.setField(service, "returnOtpInResponse", true);
    }

    @Test
    void persistsTrimmedGuardianNameWhenOtpCompletesRegistration() {
        ParentProfile parent = register("  Samsuddin Ansari  ");

        assertThat(parent.getParentName()).isEqualTo("Samsuddin Ansari");
        assertThat(parent.getParentPhone()).isEqualTo("9838482748");
    }

    @Test
    void registrationWithoutGuardianNameStillWorks() {
        ParentProfile parent = register(null);

        assertThat(parent.getParentName()).isNull();
        assertThat(parent.getParentPhone()).isEqualTo("9838482748");
    }

    private ParentProfile register(String guardianName) {
        AtomicReference<OtpSession> savedSession = new AtomicReference<>();
        when(sessions.save(any())).thenAnswer(invocation -> {
            OtpSession session = invocation.getArgument(0);
            if (session.getId() == null) {
                session.prePersist();
            }
            savedSession.set(session);
            return session;
        });
        when(sessions.findByTempToken(any())).thenAnswer(invocation -> Optional.of(savedSession.get()));

        AtomicReference<UserProfile> savedProfile = new AtomicReference<>();
        when(profiles.findByUserAccountId(any())).thenAnswer(invocation -> Optional.ofNullable(savedProfile.get()));
        when(profiles.save(any())).thenAnswer(invocation -> {
            UserProfile profile = invocation.getArgument(0);
            profile.prePersist();
            savedProfile.set(profile);
            return profile;
        });

        when(users.findByPhone("9838482748")).thenReturn(Optional.empty());
        when(users.save(any())).thenAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            if (account.getId() == null) {
                account.prePersist();
            }
            return account;
        });
        when(jwtService.generateAccessToken(any())).thenReturn("access");
        when(refreshTokenService.createRefreshToken(any(), any(), any())).thenReturn("refresh");

        OtpInitiateRequest initiate = new OtpInitiateRequest();
        initiate.setGuardianName(guardianName);
        initiate.setPhone("9838482748");
        initiate.setSide(UserSide.BOY);
        var initiated = service.initiateOtp(initiate);

        OtpVerifyRequest verify = new OtpVerifyRequest();
        verify.setTempToken(initiated.getTempToken());
        verify.setPhone("9838482748");
        verify.setOtp(initiated.getMockOtp());
        service.verifyOtp(verify);

        ArgumentCaptor<ParentProfile> parentCaptor = ArgumentCaptor.forClass(ParentProfile.class);
        org.mockito.Mockito.verify(parents).save(parentCaptor.capture());
        return parentCaptor.getValue();
    }
}
