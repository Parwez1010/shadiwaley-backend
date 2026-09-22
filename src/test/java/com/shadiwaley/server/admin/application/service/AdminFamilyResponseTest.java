package com.shadiwaley.server.admin.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shadiwaley.server.chat.infrastructure.repository.FamilyChatRoomRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmFollowUpRepository;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.media.infrastructure.repository.MediaFileRepository;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.preferences.infrastructure.repository.UserPreferencesRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.revenue.application.service.RevenueService;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminFamilyResponseTest {

    @Mock UserAccountRepository users;
    @Mock UserProfileRepository profiles;
    @Mock ParentProfileRepository parents;
    @Mock MediaFileRepository media;
    @Mock RishtaRequestRepository rishtaRequests;
    @Mock FamilyChatRoomRepository chatRooms;
    @Mock EmployeeAccountRepository employees;
    @Mock CrmCaseRepository crmCases;
    @Mock CrmFollowUpRepository followUps;
    @Mock UserPreferencesRepository preferences;
    @Mock RevenueService revenueService;
    @InjectMocks AdminDashboardService service;

    @Test
    void detailExposesRegisteredGuardianAndParentAddressWithoutLazyCollections() throws Exception {
        UUID userId = UUID.randomUUID();
        UserAccount account = new UserAccount();
        account.setId(userId);
        UserProfile profile = new UserProfile();
        profile.setId(UUID.randomUUID());
        profile.setUserAccount(account);
        SessionBoundSet<String> languages = new SessionBoundSet<>(Set.of("Urdu"));
        SessionBoundSet<String> interests = new SessionBoundSet<>(Set.of("Reading"));
        profile.setLanguagesKnown(languages);
        profile.setInterests(interests);
        ParentProfile parent = new ParentProfile();
        parent.setUserAccount(account);
        parent.setParentName("Samsuddin Ansari");
        parent.setAddress("12 Market Road, Mumbai");
        parent.setPincode("400001");

        when(users.findById(userId)).thenReturn(Optional.of(account));
        when(profiles.findByUserAccountId(userId)).thenReturn(Optional.of(profile));
        when(parents.findByUserAccountId(userId)).thenReturn(Optional.of(parent));
        when(preferences.findByUserProfileId(profile.getId())).thenReturn(Optional.empty());
        when(crmCases.findTopByUserAccountIdOrderByUpdatedAtDesc(userId)).thenReturn(Optional.empty());

        var response = service.getFamilyDetail(userId);

        assertThat(response.getParentName()).isEqualTo("Samsuddin Ansari");
        assertThat(response.getAddress()).isEqualTo("12 Market Road, Mumbai");
        assertThat(response.getPincode()).isEqualTo("400001");
        assertThat(response.getLanguagesKnown()).containsExactly("Urdu");
        assertThat(response.getInterests()).containsExactly("Reading");

        languages.close();
        interests.close();
        assertThatCode(() -> new ObjectMapper().findAndRegisterModules().writeValueAsString(response))
                .doesNotThrowAnyException();
    }

    @Test
    void detailSupportsPhoneAndSideOnlyRegistration() {
        UUID userId = UUID.randomUUID();
        UserAccount account = account(userId);

        when(users.findById(userId)).thenReturn(Optional.of(account));
        when(profiles.findByUserAccountId(userId)).thenReturn(Optional.empty());
        when(parents.findByUserAccountId(userId)).thenReturn(Optional.empty());
        when(crmCases.findTopByUserAccountIdOrderByUpdatedAtDesc(userId)).thenReturn(Optional.empty());

        var response = service.getFamilyDetail(userId);

        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.getPhone()).isEqualTo("9876543210");
        assertThat(response.getSide()).isEqualTo(account.getSide());
        assertThat(response.getProfileId()).isNull();
        assertThat(response.getParentName()).isNull();
        assertThat(response.getCandidateName()).isNull();
    }

    @Test
    void detailSupportsGuardianOnlyRegistrationWithoutProfile() {
        UUID userId = UUID.randomUUID();
        UserAccount account = account(userId);
        ParentProfile parent = new ParentProfile();
        parent.setUserAccount(account);
        parent.setParentName("Samsuddin Ansari");

        when(users.findById(userId)).thenReturn(Optional.of(account));
        when(profiles.findByUserAccountId(userId)).thenReturn(Optional.empty());
        when(parents.findByUserAccountId(userId)).thenReturn(Optional.of(parent));
        when(crmCases.findTopByUserAccountIdOrderByUpdatedAtDesc(userId)).thenReturn(Optional.empty());

        var response = service.getFamilyDetail(userId);

        assertThat(response.getParentName()).isEqualTo("Samsuddin Ansari");
        assertThat(response.getProfileId()).isNull();
        assertThat(response.getCandidateName()).isNull();
    }

    @Test
    void detailSupportsNullParentAndProfileFields() {
        UUID userId = UUID.randomUUID();
        UserAccount account = account(userId);
        UserProfile profile = new UserProfile();
        profile.setId(UUID.randomUUID());
        profile.setUserAccount(account);
        profile.setLanguagesKnown(null);
        profile.setInterests(null);
        ParentProfile parent = new ParentProfile();
        parent.setUserAccount(account);

        when(users.findById(userId)).thenReturn(Optional.of(account));
        when(profiles.findByUserAccountId(userId)).thenReturn(Optional.of(profile));
        when(parents.findByUserAccountId(userId)).thenReturn(Optional.of(parent));
        when(preferences.findByUserProfileId(profile.getId())).thenReturn(Optional.empty());
        when(crmCases.findTopByUserAccountIdOrderByUpdatedAtDesc(userId)).thenReturn(Optional.empty());

        var response = service.getFamilyDetail(userId);

        assertThat(response.getCandidateName()).isNull();
        assertThat(response.getParentName()).isNull();
        assertThat(response.getLanguagesKnown()).isNull();
        assertThat(response.getInterests()).isNull();
    }

    private UserAccount account(UUID userId) {
        UserAccount account = new UserAccount();
        account.setId(userId);
        account.setPhone("9876543210");
        account.setSide(com.shadiwaley.server.user.domain.UserSide.BOY);
        return account;
    }

    private static final class SessionBoundSet<T> extends AbstractSet<T> {
        private final Set<T> delegate;
        private boolean open = true;

        private SessionBoundSet(Set<T> delegate) {
            this.delegate = delegate;
        }

        private void close() {
            open = false;
        }

        @Override
        public Iterator<T> iterator() {
            requireOpen();
            return delegate.iterator();
        }

        @Override
        public int size() {
            requireOpen();
            return delegate.size();
        }

        private void requireOpen() {
            if (!open) {
                throw new IllegalStateException("collection session is closed");
            }
        }
    }
}
