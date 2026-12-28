package com.shadiwaley.server.consent.application.service;

import com.shadiwaley.server.media.domain.MediaReviewStatus;
import com.shadiwaley.server.media.domain.MediaType;
import com.shadiwaley.server.media.domain.MediaVisibility;
import com.shadiwaley.server.media.domain.WhatsappConsent;
import com.shadiwaley.server.media.infrastructure.entity.MediaFile;
import com.shadiwaley.server.media.infrastructure.repository.MediaFileRepository;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.mutualinterest.infrastructure.repository.MatchInterestPairRepository;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Single authoritative privacy gate governing WhatsApp & CRM photo sharing across Qabiltu.
 *
 * Policy invariant:
 * A candidate's photo is included ONLY if ALL five conditions pass:
 *   1. Approved non-deleted primary PROFILE_PHOTO exists and WhatsAppConsent is valid (!= null, != NEVER).
 *   2. MediaVisibility allows sharing (CHAT_SHAREABLE or AUTOPILOT_SHAREABLE; never PRIVATE or INTERNAL_ONLY).
 *   3. No bilateral safety block (UserBlock) and no withdrawn consent on either profile or pair.
 *   4. Verified mutual interest exists in MatchInterestPair.
 *   5. Active FamilyConsentAuthorization (Wali / guardian) is recorded for the photo owner.
 *
 * WhatsappConsent.ALWAYS and MediaVisibility.AUTOPILOT_SHAREABLE NEVER bypass mutual interest or Wali consent.
 */
@Service
@RequiredArgsConstructor
public class PhotoPrivacyGateService {

    private final MediaFileRepository mediaFileRepository;
    private final MatchInterestPairRepository matchInterestPairRepository;
    private final FamilyConsentService familyConsentService;
    private final UserSafetyService userSafetyService;

    public record PhotoGateDecision(
            boolean allowed,
            String blockedReason,
            UUID photoMediaId,
            String photoStorageKey
    ) {
        public static PhotoGateDecision allowed(UUID photoMediaId, String photoStorageKey) {
            return new PhotoGateDecision(true, null, photoMediaId, photoStorageKey);
        }

        public static PhotoGateDecision blocked(String reason) {
            return new PhotoGateDecision(false, reason, null, null);
        }
    }

    @Transactional(readOnly = true)
    public PhotoGateDecision evaluatePhotoSharing(UserProfile recipientProfile, UserProfile ownerProfile) {
        if (ownerProfile == null || ownerProfile.getId() == null) {
            return PhotoGateDecision.blocked("Candidate profile is unavailable");
        }

        // 1. Approved primary profile photo & WhatsAppConsent check
        MediaFile profilePhoto = mediaFileRepository
                .findTopByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalseOrderByCreatedAtDesc(
                        ownerProfile.getId(),
                        MediaType.PROFILE_PHOTO
                )
                .orElse(null);

        if (profilePhoto == null) {
            return PhotoGateDecision.blocked("No uploaded profile photo");
        }
        if (profilePhoto.isDeleted()) {
            return PhotoGateDecision.blocked("Candidate profile photo has been deleted");
        }
        if (profilePhoto.getReviewStatus() != MediaReviewStatus.APPROVED) {
            return PhotoGateDecision.blocked("Candidate profile photo is pending moderation approval");
        }
        if (profilePhoto.getWhatsappConsent() == WhatsappConsent.NEVER) {
            return PhotoGateDecision.blocked("Candidate family has restricted WhatsApp photo sharing (Parda Policy)");
        }
        if (profilePhoto.getWhatsappConsent() == null) {
            return PhotoGateDecision.blocked("WhatsApp photo sharing consent has not been recorded (Parda Policy)");
        }

        // 2. MediaVisibility check (PRIVATE & INTERNAL_ONLY always withheld; ALWAYS/AUTOPILOT_SHAREABLE still subject to gates 3-5)
        MediaVisibility visibility = profilePhoto.getVisibility();
        if (visibility == null || visibility == MediaVisibility.PRIVATE || visibility == MediaVisibility.INTERNAL_ONLY) {
            return PhotoGateDecision.blocked("Candidate photo visibility is marked private or internal-only (Parda Policy)");
        }

        // 3. Account/profile status, recipient context, bilateral UserBlock & consent withdrawal check
        if (ownerProfile.getUserAccount() != null
                && ownerProfile.getUserAccount().getAccountStatus() != null
                && !"ACTIVE".equalsIgnoreCase(ownerProfile.getUserAccount().getAccountStatus())) {
            return PhotoGateDecision.blocked("Candidate account is not active");
        }
        if (ownerProfile.getProfileStatus() != ProfileStatus.LIVE
                && ownerProfile.getProfileStatus() != ProfileStatus.VERIFIED) {
            return PhotoGateDecision.blocked("Candidate profile is not active for matchmaking");
        }

        if (recipientProfile == null
                || recipientProfile.getId() == null
                || recipientProfile.getUserAccount() == null
                || ownerProfile.getUserAccount() == null) {
            return PhotoGateDecision.blocked(
                    "Mutual interest and Wali consent require both recipient and candidate family context (Parda Policy)"
            );
        }

        if (userSafetyService.isBlockedBetween(
                recipientProfile.getUserAccount().getId(),
                ownerProfile.getUserAccount().getId())) {
            return PhotoGateDecision.blocked("Photo withheld due to a safety block between these families (Parda Policy)");
        }

        if (familyConsentService.isConsentWithdrawnForProfile(ownerProfile)) {
            return PhotoGateDecision.blocked("Candidate/Wali consent has been withdrawn (Parda Policy)");
        }
        if (familyConsentService.isConsentWithdrawnForProfile(recipientProfile)) {
            return PhotoGateDecision.blocked("Recipient family/Wali consent has been withdrawn (Parda Policy)");
        }
        if (familyConsentService.isConsentWithdrawnBetween(recipientProfile.getId(), ownerProfile.getId())) {
            return PhotoGateDecision.blocked("Family or Wali consent for this match has been withdrawn (Parda Policy)");
        }

        // 4. Verified mutual interest check via MatchInterestPair (WhatsappConsent.ALWAYS does NOT bypass this)
        CanonicalPairKey key = CanonicalPairKey.of(recipientProfile.getId(), ownerProfile.getId());
        MatchInterestPair pair = matchInterestPairRepository.findByPairKey(key.pairKey()).orElse(null);
        if (pair == null) {
            return PhotoGateDecision.blocked(
                    "Photo withheld until mutual interest is recorded by both families (Parda Policy)"
            );
        }
        if (pair.getMutualState() == MutualInterestState.INTEREST_WITHDRAWN) {
            return PhotoGateDecision.blocked(
                    "Photo withheld because match interest or consent was withdrawn (Parda Policy)"
            );
        }
        if (pair.getMutualState() == MutualInterestState.ONE_SIDE_REJECTED) {
            return PhotoGateDecision.blocked(
                    "Photo withheld because one family declined progression (Parda Policy)"
            );
        }
        if (pair.getMutualState() == MutualInterestState.BLOCKED_OR_INELIGIBLE) {
            return PhotoGateDecision.blocked(
                    "Photo withheld because this match pair is blocked or ineligible (Parda Policy)"
            );
        }

        boolean bothSidesInterested = pair.getSideADecision() == SideInterestDecision.INTERESTED
                && pair.getSideBDecision() == SideInterestDecision.INTERESTED;
        boolean formallyAccepted = (pair.getFormalProposal() != null
                && pair.getFormalProposal().getStatus() == ProposalStatus.ACCEPTED)
                || (pair.getFormalRishtaRequest() != null
                && pair.getFormalRishtaRequest().getStatus() == RishtaRequestStatus.ACCEPTED);

        if (!bothSidesInterested && !formallyAccepted) {
            return PhotoGateDecision.blocked(
                    "Photo withheld until verified mutual interest is confirmed by both families (Parda Policy)"
            );
        }

        // 5. Active FamilyConsentAuthorization (Wali / guardian) check (WhatsappConsent.ALWAYS does NOT bypass this)
        if (!familyConsentService.hasActiveAuthorizationForPair(ownerProfile, recipientProfile.getId())) {
            return PhotoGateDecision.blocked(
                    "Wali / family consent authorization must be recorded before sharing photos (Parda Policy)"
            );
        }

        return PhotoGateDecision.allowed(profilePhoto.getId(), profilePhoto.getStorageKey());
    }
}
