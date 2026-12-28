package com.shadiwaley.server.crm.recommendation.application.service;

import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.consent.application.service.PhotoPrivacyGateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import com.shadiwaley.server.crm.recommendation.dto.PrivacySafeCandidateCardData;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.safety.infrastructure.repository.UserBlockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RecommendationPrivacyConsentService {

    private final PhotoPrivacyGateService photoPrivacyGateService;
    private final ParentProfileRepository parentProfileRepository;
    private final UserBlockRepository userBlockRepository;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    public void validateCandidateEligibility(UserProfile customerProfile, UserProfile candidateProfile) {
        if (customerProfile == null || candidateProfile == null) {
            throw new IllegalArgumentException("Customer profile and candidate profile must both be present");
        }

        if (Objects.equals(customerProfile.getId(), candidateProfile.getId())) {
            throw new IllegalArgumentException("Cannot recommend customer profile to themselves");
        }

        if (customerProfile.getUserAccount() == null || candidateProfile.getUserAccount() == null) {
            throw new IllegalArgumentException("Profiles must have valid associated user accounts");
        }

        // Account status checks
        String customerAccountStatus = customerProfile.getUserAccount().getAccountStatus();
        if (customerAccountStatus != null && !"ACTIVE".equalsIgnoreCase(customerAccountStatus)) {
            throw new IllegalStateException("Customer account is not active (Status: " + customerAccountStatus + ")");
        }

        String candidateAccountStatus = candidateProfile.getUserAccount().getAccountStatus();
        if (candidateAccountStatus != null && !"ACTIVE".equalsIgnoreCase(candidateAccountStatus)) {
            throw new IllegalStateException("Candidate account is not active (Status: " + candidateAccountStatus + ")");
        }

        // Opposite side check
        if (customerProfile.getUserAccount().getSide() == candidateProfile.getUserAccount().getSide()) {
            throw new IllegalArgumentException("Cannot recommend profile of the same side ("
                    + customerProfile.getUserAccount().getSide() + ")");
        }

        // Matchmaking candidate profile status check
        ProfileStatus status = candidateProfile.getProfileStatus();
        if (status != ProfileStatus.LIVE && status != ProfileStatus.VERIFIED) {
            throw new IllegalStateException("Candidate profile is not active for matchmaking (Status: " + status + ")");
        }

        // Safety blocks: check bilateral block
        UUID customerUserId = customerProfile.getUserAccount().getId();
        UUID candidateUserId = candidateProfile.getUserAccount().getId();
        if (userBlockRepository.existsByBlockerUserIdAndBlockedUserId(customerUserId, candidateUserId)
                || userBlockRepository.existsByBlockerUserIdAndBlockedUserId(candidateUserId, customerUserId)) {
            throw new IllegalStateException("Cannot recommend candidate due to safety restriction between users");
        }

        if (profileAvailabilityService != null) {
            profileAvailabilityService.assertProfilesAvailableForMatchmaking(
                    customerProfile.getId(),
                    candidateProfile.getId(),
                    false
            );
        }
    }

    public PrivacySafeCandidateCardData extractPrivacySafeCardData(UserProfile candidateProfile) {
        return extractPrivacySafeCardData(null, candidateProfile);
    }

    public PrivacySafeCandidateCardData extractPrivacySafeCardData(UserProfile customerProfile, UserProfile candidateProfile) {
        ParentProfile parentProfile = candidateProfile.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(candidateProfile.getUserAccount().getId()).orElse(null)
                : null;

        PhotoPrivacyGateService.PhotoGateDecision photoDecision =
                photoPrivacyGateService.evaluatePhotoSharing(customerProfile, candidateProfile);

        boolean photoAuthorized = photoDecision.allowed();
        String photoOmissionReason = photoDecision.blockedReason();
        UUID photoMediaId = photoDecision.photoMediaId();
        String storageKey = photoDecision.photoStorageKey();

        return PrivacySafeCandidateCardData.builder()
                .candidateProfileId(candidateProfile.getId())
                .displayId(candidateProfile.getDisplayId())
                .candidateFirstName(candidateProfile.getCandidateFirstName())
                .age(candidateProfile.getCandidateAge() != null ? candidateProfile.getCandidateAge().intValue() : null)
                .heightCm(candidateProfile.getCandidateHeightCm() != null ? candidateProfile.getCandidateHeightCm().intValue() : null)
                .district(parentProfile != null ? parentProfile.getDistrict() : null)
                .state(parentProfile != null ? parentProfile.getState() : null)
                .maslak(parentProfile != null ? parentProfile.getMaslak() : null)
                .caste(parentProfile != null ? parentProfile.getCaste() : null)
                .education(candidateProfile.getEducation())
                .professionType(candidateProfile.getProfessionType())
                .professionTitle(candidateProfile.getProfessionTitle())
                .monthlyIncome(candidateProfile.getMonthlyIncome())
                .familyType(candidateProfile.getFamilyType())
                .maritalStatus(candidateProfile.getMaritalStatus() != null ? candidateProfile.getMaritalStatus().name() : null)
                .photoAuthorized(photoAuthorized)
                .photoOmissionReason(photoOmissionReason)
                .profilePhotoMediaId(photoMediaId)
                .photoStorageKey(storageKey)
                .build();
    }
}
