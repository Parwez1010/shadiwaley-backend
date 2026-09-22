package com.shadiwaley.server.onboarding.application.service;

import com.shadiwaley.server.engagement.application.service.MilestoneService;
import com.shadiwaley.server.onboarding.dto.request.OnboardingProfileUpsertRequest;
import com.shadiwaley.server.onboarding.dto.request.ParentInfoRequest;
import com.shadiwaley.server.onboarding.dto.request.ProfileInfoRequest;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.preferences.infrastructure.entity.UserPreferences;
import com.shadiwaley.server.preferences.infrastructure.repository.UserPreferencesRepository;
import com.shadiwaley.server.profile.application.service.ProfileCompletionService;
import com.shadiwaley.server.profile.dto.response.ProfileCompletionResponse;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OnboardingParentFieldsTest {

    @Mock UserAccountRepository users;
    @Mock UserProfileRepository profiles;
    @Mock ParentProfileRepository parents;
    @Mock UserPreferencesRepository preferences;
    @Mock ProfileCompletionService completionService;
    @Mock MilestoneService milestoneService;
    @InjectMocks OnboardingService service;

    private UUID userId;
    private ParentProfile parent;
    private UserProfile profile;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        UserAccount account = new UserAccount();
        account.setId(userId);
        parent = new ParentProfile();
        parent.setUserAccount(account);
        parent.setParentName("Samsuddin Ansari");
        parent.setPincode("400001");
        profile = new UserProfile();
        profile.setId(UUID.randomUUID());
        profile.setUserAccount(account);

        when(users.findById(userId)).thenReturn(Optional.of(account));
        when(profiles.findByUserAccountId(userId)).thenReturn(Optional.of(profile));
        when(parents.findByUserAccountId(userId)).thenReturn(Optional.of(parent));
        when(preferences.findByUserProfileId(profile.getId())).thenReturn(Optional.of(new UserPreferences()));
        when(completionService.recalculateAndApplyForCustomerOnboarding(any(), any(), any()))
                .thenReturn(ProfileCompletionResponse.builder().profileId(profile.getId()).build());
    }

    @Test
    void validAdminPayloadIncludingSymbolicBloodGroupCanBeApplied() {
        ProfileInfoRequest profileRequest = new ProfileInfoRequest();
        profileRequest.setCandidateFirstName("Samreen");
        profileRequest.setCandidateAge((short) 23);
        profileRequest.setCandidateHeightCm((short) 135);
        profileRequest.setEducation("OTHER");
        profileRequest.setProfessionType("SELF_EMPLOYED");
        profileRequest.setDateOfBirth(LocalDate.of(2003, 4, 18));
        profileRequest.setBloodGroup("A_POSITIVE");
        profileRequest.setComplexion("VERY_FAIR");
        profileRequest.setMotherTongue("ARABIC");

        OnboardingProfileUpsertRequest request = new OnboardingProfileUpsertRequest();
        request.setProfile(profileRequest);
        service.upsertProfileForUser(userId, request);

        assertThat(profile.getBloodGroup()).isEqualTo("A_POSITIVE");
        assertThat(profile.getProfessionType()).isEqualTo("SELF_EMPLOYED");
    }

    @Test
    void addressAndPincodeUpdateWithoutErasingGuardianOrOmittedFields() {
        ParentInfoRequest firstParentUpdate = new ParentInfoRequest();
        firstParentUpdate.setAddress("12 Market Road, Mumbai");
        firstParentUpdate.setPincode("400002");
        OnboardingProfileUpsertRequest firstUpdate = new OnboardingProfileUpsertRequest();
        firstUpdate.setParent(firstParentUpdate);
        service.upsertProfileForUser(userId, firstUpdate);

        assertThat(parent.getParentName()).isEqualTo("Samsuddin Ansari");
        assertThat(parent.getAddress()).isEqualTo("12 Market Road, Mumbai");
        assertThat(parent.getPincode()).isEqualTo("400002");

        ParentInfoRequest secondParentUpdate = new ParentInfoRequest();
        secondParentUpdate.setAddress("44 New Market Road, Mumbai");
        OnboardingProfileUpsertRequest secondUpdate = new OnboardingProfileUpsertRequest();
        secondUpdate.setParent(secondParentUpdate);
        service.upsertProfileForUser(userId, secondUpdate);

        assertThat(parent.getParentName()).isEqualTo("Samsuddin Ansari");
        assertThat(parent.getAddress()).isEqualTo("44 New Market Road, Mumbai");
        assertThat(parent.getPincode()).isEqualTo("400002");
    }
}
