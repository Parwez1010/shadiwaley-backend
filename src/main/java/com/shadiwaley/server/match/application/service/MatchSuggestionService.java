package com.shadiwaley.server.match.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import org.springframework.context.annotation.Lazy;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.recommendation.application.service.CrmRecommendationService;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationLifecycleManager;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.crm.recommendation.dto.RecommendationActionOption;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.crm.recommendation.infrastructure.repository.CrmMatchRecommendationRepository;
import com.shadiwaley.server.match.dto.response.CompatibilityResponse;
import com.shadiwaley.server.match.dto.response.MatchFilterMetadataResponse;
import com.shadiwaley.server.match.dto.response.MatchSourceProfileResponse;
import com.shadiwaley.server.match.dto.response.MatchSuggestionPageResponse;
import com.shadiwaley.server.match.dto.response.MatchSuggestionResponse;
import com.shadiwaley.server.match.dto.response.ProposalEligibilityResult;
import com.shadiwaley.server.match.dto.response.ScoreRangeResponse;
import com.shadiwaley.server.media.domain.MediaReviewStatus;
import com.shadiwaley.server.media.domain.MediaType;
import com.shadiwaley.server.media.infrastructure.entity.MediaFile;
import com.shadiwaley.server.media.infrastructure.repository.MediaFileRepository;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.preferences.infrastructure.entity.UserPreferences;
import com.shadiwaley.server.preferences.infrastructure.repository.UserPreferencesRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MatchSuggestionService {

    private final UserProfileRepository userProfileRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final CrmCaseRepository crmCaseRepository;
    private final ProposalRepository proposalRepository;

    private final MatchScoreEngineService matchScoreEngineService;
    private final ProposalEligibilityService proposalEligibilityService;
    private final AuditLogService auditLogService;
    private final MediaFileRepository mediaFileRepository;
    private final CrmMatchRecommendationRepository recommendationRepository;
    private final RecommendationLifecycleManager lifecycleManager;
    private final CrmRecommendationService crmRecommendationService;
    private final MutualInterestService mutualInterestService;
    private final FamilyConsentService familyConsentService;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    public MatchSuggestionService(
            UserProfileRepository userProfileRepository,
            ParentProfileRepository parentProfileRepository,
            UserPreferencesRepository userPreferencesRepository,
            CrmCaseRepository crmCaseRepository,
            ProposalRepository proposalRepository,
            MatchScoreEngineService matchScoreEngineService,
            ProposalEligibilityService proposalEligibilityService,
            AuditLogService auditLogService,
            MediaFileRepository mediaFileRepository,
            CrmMatchRecommendationRepository recommendationRepository,
            RecommendationLifecycleManager lifecycleManager,
            CrmRecommendationService crmRecommendationService
    ) {
        this(
                userProfileRepository,
                parentProfileRepository,
                userPreferencesRepository,
                crmCaseRepository,
                proposalRepository,
                matchScoreEngineService,
                proposalEligibilityService,
                auditLogService,
                mediaFileRepository,
                recommendationRepository,
                lifecycleManager,
                crmRecommendationService,
                null,
                null
        );
    }

    @Autowired
    public MatchSuggestionService(
            UserProfileRepository userProfileRepository,
            ParentProfileRepository parentProfileRepository,
            UserPreferencesRepository userPreferencesRepository,
            CrmCaseRepository crmCaseRepository,
            ProposalRepository proposalRepository,
            MatchScoreEngineService matchScoreEngineService,
            ProposalEligibilityService proposalEligibilityService,
            AuditLogService auditLogService,
            MediaFileRepository mediaFileRepository,
            CrmMatchRecommendationRepository recommendationRepository,
            RecommendationLifecycleManager lifecycleManager,
            CrmRecommendationService crmRecommendationService,
            MutualInterestService mutualInterestService,
            FamilyConsentService familyConsentService
    ) {
        this.userProfileRepository = userProfileRepository;
        this.parentProfileRepository = parentProfileRepository;
        this.userPreferencesRepository = userPreferencesRepository;
        this.crmCaseRepository = crmCaseRepository;
        this.proposalRepository = proposalRepository;
        this.matchScoreEngineService = matchScoreEngineService;
        this.proposalEligibilityService = proposalEligibilityService;
        this.auditLogService = auditLogService;
        this.mediaFileRepository = mediaFileRepository;
        this.recommendationRepository = recommendationRepository;
        this.lifecycleManager = lifecycleManager;
        this.crmRecommendationService = crmRecommendationService;
        this.mutualInterestService = mutualInterestService;
        this.familyConsentService = familyConsentService;
    }

    @Transactional(readOnly = true)
    public MatchSuggestionPageResponse getSuggestions(
            UUID profileId,
            int page,
            int size,
            String search,
            String district,
            String state,
            String caste,
            String maslak,
            Short minAge,
            Short maxAge,
            String education,
            String professionType,
            String familyType,
            Integer minIncome,
            Integer maxIncome,
            Boolean verifiedOnly,
            Boolean hasPhotoOnly,
            Boolean notPreviouslyProposed,
            String readiness,
            Integer minScore,
            Integer maxScore,
            String sort
    ) {
        UserProfile source = userProfileRepository.findById(profileId)
                .orElseThrow(() -> new EntityNotFoundException("Source profile not found"));

        auditLogService.record(
                AuditAction.MATCH_SUGGESTIONS_VIEWED,
                AuditEntityType.USER_PROFILE,
                source.getId(),
                "Match suggestions viewed"
        );

        boolean filtersApplied =
                !isBlank(search)
                        || !isBlank(district)
                        || !isBlank(state)
                        || !isBlank(caste)
                        || !isBlank(maslak)
                        || minAge != null
                        || maxAge != null
                        || !isBlank(education)
                        || !isBlank(professionType)
                        || !isBlank(familyType)
                        || minIncome != null
                        || maxIncome != null
                        || Boolean.TRUE.equals(verifiedOnly)
                        || Boolean.TRUE.equals(hasPhotoOnly)
                        || Boolean.TRUE.equals(notPreviouslyProposed)
                        || !isBlank(readiness)
                        || minScore != null
                        || maxScore != null;

        if (filtersApplied) {
            auditLogService.record(
                    AuditAction.MATCH_FILTER_APPLIED,
                    AuditEntityType.USER_PROFILE,
                    source.getId(),
                    "Match filters applied"
            );
        }

        ParentProfile sourceParent = parentProfileRepository
                .findByUserAccountId(source.getUserAccount().getId())
                .orElse(null);

        UserPreferences preferences = userPreferencesRepository
                .findByUserProfileId(source.getId())
                .orElse(null);

        CrmCase crmCase = crmCaseRepository
                .findTopByUserAccountIdOrderByUpdatedAtDesc(source.getUserAccount().getId())
                .orElse(null);

        int pageNumber = Math.max(page, 0);
        int pageSize = Math.min(Math.max(size, 1), 50);

        if (profileAvailabilityService != null && !profileAvailabilityService.isProfileAvailable(source.getId())) {
            return MatchSuggestionPageResponse.builder()
                    .sourceProfile(toSourceProfileResponse(source, sourceParent, crmCase))
                    .matches(List.of())
                    .filters(defaultFilters())
                    .page(pageNumber)
                    .size(pageSize)
                    .totalElements(0)
                    .totalPages(0)
                    .last(true)
                    .build();
        }

        String cleanEducation = isBlank(education) ? null : education.trim();
        String cleanProfession = isBlank(professionType) ? null : professionType.trim();
        String cleanFamily = isBlank(familyType) ? null : familyType.trim();

        List<UserProfile> allEligibleCandidates = userProfileRepository.findFilteredEligibleMatchesList(
                source.getUserAccount().getSide(),
                source.getId(),
                verifiedOnly,
                minAge,
                maxAge,
                minIncome,
                maxIncome,
                cleanEducation,
                cleanProfession,
                cleanFamily
        );

        if (allEligibleCandidates.isEmpty()) {
            return MatchSuggestionPageResponse.builder()
                    .sourceProfile(toSourceProfileResponse(source, sourceParent, crmCase))
                    .matches(List.of())
                    .filters(defaultFilters())
                    .page(pageNumber)
                    .size(pageSize)
                    .totalElements(0)
                    .totalPages(0)
                    .last(true)
                    .build();
        }

        // Batch preloading to eliminate N+1 queries
        Set<UUID> candidateUserAccountIds = allEligibleCandidates.stream()
                .map(c -> c.getUserAccount().getId())
                .collect(Collectors.toSet());
        Map<UUID, ParentProfile> parentProfileMap = parentProfileRepository
                .findByUserAccountIdIn(candidateUserAccountIds)
                .stream()
                .collect(Collectors.toMap(p -> p.getUserAccount().getId(), p -> p, (a, b) -> a));

        Set<UUID> candidateProfileIds = allEligibleCandidates.stream()
                .map(UserProfile::getId)
                .collect(Collectors.toSet());
        Map<UUID, MediaFile> mediaFileMap = mediaFileRepository
                .findPrimaryMediaByUserProfileIdIn(candidateProfileIds, MediaType.PROFILE_PHOTO)
                .stream()
                .collect(Collectors.toMap(m -> m.getUserProfile().getId(), m -> m, (a, b) -> a));

        List<Proposal> proposals = proposalRepository
                .findProposalsBetweenSourceAndTargets(source.getId(), candidateProfileIds);
        Map<UUID, Proposal> proposalMap = new HashMap<>();
        for (Proposal p : proposals) {
            UUID partnerId = p.getFromProfile().getId().equals(source.getId())
                    ? p.getToProfile().getId()
                    : p.getFromProfile().getId();
            proposalMap.putIfAbsent(partnerId, p);
        }

        Map<UUID, CrmMatchRecommendation> recommendationMap = recommendationRepository
                .findByCustomerProfileIdAndCandidateProfileIdIn(source.getId(), candidateProfileIds)
                .stream()
                .collect(Collectors.toMap(r -> r.getCandidateProfile().getId(), r -> r, (a, b) -> a));

        Map<String, MatchInterestPair> pairMap = mutualInterestService != null && !allEligibleCandidates.isEmpty()
                ? mutualInterestService.findPairsByKeys(
                        allEligibleCandidates.stream()
                                .map(c -> CanonicalPairKey.pairKey(source.getId(), c.getId()))
                                .toList()
                )
                : Map.of();

        List<MatchSuggestionResponse> suggestions = allEligibleCandidates.stream()
                .map(candidate -> toSuggestionResponse(
                        crmCase,
                        source,
                        candidate,
                        sourceParent,
                        preferences,
                        parentProfileMap.get(candidate.getUserAccount().getId()),
                        proposalMap.get(candidate.getId()),
                        mediaFileMap.get(candidate.getId()),
                        recommendationMap.get(candidate.getId()),
                        pairMap.get(CanonicalPairKey.pairKey(source.getId(), candidate.getId()))
                ))
                .toList();

        List<MatchSuggestionResponse> filtered = suggestions.stream()
                .filter(m -> isBlank(search)
                        || contains(m.getCandidateName(), search)
                        || contains(m.getParentName(), search)
                        || contains(m.getParentPhone(), search)
                        || contains(m.getDistrict(), search)
                        || contains(m.getCaste(), search)
                        || contains(m.getMaslak(), search)
                        || contains(m.getEducation(), search)
                        || contains(m.getProfessionType(), search))
                .filter(m -> isBlank(district) || equalsIgnoreCase(m.getDistrict(), district))
                .filter(m -> isBlank(state) || equalsIgnoreCase(m.getState(), state))
                .filter(m -> isBlank(caste) || equalsIgnoreCase(m.getCaste(), caste))
                .filter(m -> isBlank(maslak) || equalsIgnoreCase(m.getMaslak(), maslak))
                .filter(m -> isBlank(education) || equalsIgnoreCase(m.getEducation(), education))
                .filter(m -> isBlank(professionType) || equalsIgnoreCase(m.getProfessionType(), professionType))
                .filter(m -> isBlank(familyType) || equalsIgnoreCase(m.getFamilyType(), familyType))
                .filter(m -> minAge == null || (m.getAge() != null && m.getAge() >= minAge))
                .filter(m -> maxAge == null || (m.getAge() != null && m.getAge() <= maxAge))
                .filter(m -> minIncome == null || (m.getMonthlyIncome() != null && m.getMonthlyIncome() >= minIncome))
                .filter(m -> maxIncome == null || (m.getMonthlyIncome() != null && m.getMonthlyIncome() <= maxIncome))
                .filter(m -> !Boolean.TRUE.equals(verifiedOnly) || m.isVerified())
                .filter(m -> !Boolean.TRUE.equals(hasPhotoOnly) || m.isHasProfilePhoto())
                .filter(m -> !Boolean.TRUE.equals(notPreviouslyProposed) || !m.isAlreadyProposed())
                .filter(m -> isBlank(readiness) || equalsIgnoreCase(m.getDispatchReadiness(), readiness))
                .filter(m -> minScore == null || (m.getCompatibilityScore() != null && m.getCompatibilityScore() >= minScore))
                .filter(m -> maxScore == null || (m.getCompatibilityScore() != null && m.getCompatibilityScore() <= maxScore))
                .sorted(getMatchSortComparator(sort))
                .toList();

        int totalElements = filtered.size();
        int totalPages = (int) Math.ceil((double) totalElements / (double) pageSize);

        int fromIndex = pageNumber * pageSize;
        List<MatchSuggestionResponse> pageContent;
        if (fromIndex >= totalElements) {
            pageContent = List.of();
        } else {
            int toIndex = Math.min(fromIndex + pageSize, totalElements);
            pageContent = filtered.subList(fromIndex, toIndex);
        }

        boolean isLast = totalPages == 0 || pageNumber >= totalPages - 1;

        return MatchSuggestionPageResponse.builder()
                .sourceProfile(toSourceProfileResponse(source, sourceParent, crmCase))
                .matches(pageContent)
                .filters(defaultFilters())
                .page(pageNumber)
                .size(pageSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .last(isLast)
                .build();
    }

    @Transactional(readOnly = true)
    public CompatibilityResponse compatibility(
            UUID profileAId,
            UUID profileBId
    ) {
        UserProfile source = userProfileRepository.findById(profileAId)
                .orElseThrow(() -> new EntityNotFoundException("Source profile not found"));

        UserProfile target = userProfileRepository.findById(profileBId)
                .orElseThrow(() -> new EntityNotFoundException("Target profile not found"));

        auditLogService.record(
                AuditAction.COMPATIBILITY_VIEWED,
                AuditEntityType.USER_PROFILE,
                source.getId(),
                "Compatibility viewed with profile " + target.getId()
        );

        ParentProfile sourceParent = parentProfileRepository
                .findByUserAccountId(source.getUserAccount().getId())
                .orElse(null);

        ParentProfile targetParent = parentProfileRepository
                .findByUserAccountId(target.getUserAccount().getId())
                .orElse(null);

        UserPreferences preferences = userPreferencesRepository
                .findByUserProfileId(source.getId())
                .orElse(null);

        return matchScoreEngineService.calculate(
                source,
                target,
                sourceParent,
                targetParent,
                preferences
        );
    }

    @Transactional(readOnly = true)
    public MatchSuggestionResponse getCandidatePreview(
            UUID sourceProfileId,
            UUID targetProfileId
    ) {
        UserProfile source = userProfileRepository.findById(sourceProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Source profile not found"));

        UserProfile target = userProfileRepository.findById(targetProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Target profile not found"));

        auditLogService.record(
                AuditAction.CANDIDATE_PREVIEW_OPENED,
                AuditEntityType.USER_PROFILE,
                target.getId(),
                "Candidate preview opened from Find Matches"
        );

        ParentProfile sourceParent = parentProfileRepository
                .findByUserAccountId(source.getUserAccount().getId())
                .orElse(null);

        UserPreferences preferences = userPreferencesRepository
                .findByUserProfileId(source.getId())
                .orElse(null);

        CrmCase crmCase = crmCaseRepository
                .findTopByUserAccountIdOrderByUpdatedAtDesc(source.getUserAccount().getId())
                .orElse(null);

        ParentProfile targetParent = parentProfileRepository
                .findByUserAccountId(target.getUserAccount().getId())
                .orElse(null);

        Proposal latestProposal = proposalRepository
                .findTopByProfiles(source.getId(), target.getId())
                .orElse(null);

        MediaFile profilePhoto = mediaFileRepository
                .findTopByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalseOrderByCreatedAtDesc(
                        target.getId(),
                        MediaType.PROFILE_PHOTO
                )
                .orElse(null);

        CrmMatchRecommendation rec = recommendationRepository
                .findByCustomerProfileIdAndCandidateProfileIdWithProfiles(source.getId(), target.getId())
                .orElse(null);

        return toSuggestionResponse(
                crmCase,
                source,
                target,
                sourceParent,
                preferences,
                targetParent,
                latestProposal,
                profilePhoto,
                rec
        );
    }

    private MatchSuggestionResponse toSuggestionResponse(
            CrmCase crmCase,
            UserProfile source,
            UserProfile candidate,
            ParentProfile sourceParent,
            UserPreferences preferences
    ) {
        ParentProfile targetParent = parentProfileRepository
                .findByUserAccountId(candidate.getUserAccount().getId())
                .orElse(null);

        Proposal latestProposal = proposalRepository
                .findTopByProfiles(source.getId(), candidate.getId())
                .orElse(null);

        MediaFile profilePhoto = mediaFileRepository
                .findTopByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalseOrderByCreatedAtDesc(
                        candidate.getId(),
                        MediaType.PROFILE_PHOTO
                )
                .orElse(null);

        CrmMatchRecommendation rec = recommendationRepository
                .findByCustomerProfileIdAndCandidateProfileIdWithProfiles(source.getId(), candidate.getId())
                .orElse(null);

        return toSuggestionResponse(
                crmCase,
                source,
                candidate,
                sourceParent,
                preferences,
                targetParent,
                latestProposal,
                profilePhoto,
                rec
        );
    }

    private MatchSuggestionResponse toSuggestionResponse(
            CrmCase crmCase,
            UserProfile source,
            UserProfile candidate,
            ParentProfile sourceParent,
            UserPreferences preferences,
            ParentProfile targetParent,
            Proposal latestProposal,
            MediaFile profilePhoto,
            CrmMatchRecommendation rec
    ) {
        MatchInterestPair pair = mutualInterestService != null
                ? mutualInterestService.findPairsByKeys(List.of(CanonicalPairKey.pairKey(source.getId(), candidate.getId())))
                        .get(CanonicalPairKey.pairKey(source.getId(), candidate.getId()))
                : null;
        return toSuggestionResponse(
                crmCase, source, candidate, sourceParent, preferences, targetParent, latestProposal, profilePhoto, rec, pair
        );
    }

    private MatchSuggestionResponse toSuggestionResponse(
            CrmCase crmCase,
            UserProfile source,
            UserProfile candidate,
            ParentProfile sourceParent,
            UserPreferences preferences,
            ParentProfile targetParent,
            Proposal latestProposal,
            MediaFile profilePhoto,
            CrmMatchRecommendation rec,
            MatchInterestPair pair
    ) {
        CompatibilityResponse compatibility = matchScoreEngineService.calculate(
                source,
                candidate,
                sourceParent,
                targetParent,
                preferences
        );

        boolean alreadyProposed = latestProposal != null;

        boolean alreadyAccepted = latestProposal != null
                && latestProposal.getStatus() == ProposalStatus.ACCEPTED;

        ProposalEligibilityResult eligibility =
                proposalEligibilityService.checkEligibility(
                        crmCase,
                        source,
                        candidate,
                        alreadyProposed,
                        alreadyAccepted,
                        compatibility.getTotalScore()
                );

        boolean hasProfilePhoto = profilePhoto != null;

        boolean profilePhotoVerified = profilePhoto != null
                && profilePhoto.getReviewStatus() == MediaReviewStatus.APPROVED;

        boolean previouslyShared = rec != null && rec.getShareCount() > 0;
        int shareCount = rec != null ? rec.getShareCount() : 0;
        Instant lastSharedAt = rec != null ? rec.getLastSharedAt() : null;
        String lastFeedbackStatus = rec != null && rec.getCurrentStatus() != null ? rec.getCurrentStatus().name() : null;
        boolean hasPendingFeedback = rec != null && (
                rec.getCurrentStatus() == RecommendationStatus.AWAITING_FEEDBACK
                || rec.getCurrentStatus() == RecommendationStatus.MAYBE
        );
        boolean canReshare = rec != null ? lifecycleManager.canReshareRecommendation(rec) : true;
        String reshareBlockReason = rec != null ? lifecycleManager.getReshareBlockReasonForRecommendation(rec) : null;
        boolean formalWorkflowLinked = rec != null && (rec.getFormalProposal() != null || rec.getFormalRishtaRequest() != null);
        List<RecommendationActionOption> availableActions = crmRecommendationService != null
                ? crmRecommendationService.determineAvailableActions(rec, source, candidate)
                : List.of();

        boolean customerAuthorized = familyConsentService != null
                && familyConsentService.hasActiveAuthorizationForPair(source, candidate.getId());
        boolean candidateAuthorized = familyConsentService != null
                && familyConsentService.hasActiveAuthorizationForPair(candidate, source.getId());
        MutualInterestState mutualState = pair != null && pair.getMutualState() != null
                ? pair.getMutualState()
                : MutualInterestState.NO_INTEREST;

        return MatchSuggestionResponse.builder()
                .profileId(candidate.getId())
                .userId(candidate.getUserAccount().getId())
                .displayId(candidate.getDisplayId())
                .businessId(candidate.getDisplayId())
                .candidateName(candidate.getCandidateFirstName())

                .parentName(targetParent != null ? targetParent.getParentName() : null)
                .parentPhone(targetParent != null ? targetParent.getParentPhone() : null)

                .side(candidate.getUserAccount().getSide() != null
                        ? candidate.getUserAccount().getSide().name()
                        : null)

                .age(candidate.getCandidateAge() != null
                        ? Integer.valueOf(candidate.getCandidateAge())
                        : null)

                .heightCm(candidate.getCandidateHeightCm() != null
                        ? candidate.getCandidateHeightCm().intValue()
                        : null)

                .district(targetParent != null ? targetParent.getDistrict() : null)
                .state(targetParent != null ? targetParent.getState() : null)
                .caste(targetParent != null ? targetParent.getCaste() : null)
                .maslak(targetParent != null ? targetParent.getMaslak() : null)

                .education(candidate.getEducation())
                .professionType(candidate.getProfessionType())
                .professionTitle(candidate.getProfessionTitle())
                .monthlyIncome(candidate.getMonthlyIncome())
                .familyType(candidate.getFamilyType())

                .profileStatus(candidate.getProfileStatus() != null
                        ? candidate.getProfileStatus().name()
                        : null)

                .completionPct(
                        candidate.getCompletionPct() != null
                                ? candidate.getCompletionPct().intValue()
                                : null
                )
                .verified(candidate.getProfileStatus() != null
                        && (
                        candidate.getProfileStatus().name().equals("LIVE")
                                || candidate.getProfileStatus().name().equals("VERIFIED")
                ))

                .hasProfilePhoto(hasProfilePhoto)
                .profilePhotoMediaId(profilePhoto != null ? profilePhoto.getId() : null)
                .profilePhotoViewUrl(profilePhoto != null
                        ? "/api/v1/admin/review/media/" + profilePhoto.getId() + "/view"
                        : null)
                .profilePhotoVerified(profilePhotoVerified)
                .idProofVerified(false)
                .incomeProofVerified(false)

                .compatibilityScore(compatibility.getTotalScore())
                .matchGrade(compatibility.getMatchGrade())

                .dispatchReadiness(eligibility.getDispatchReadiness())

                .alreadyProposed(alreadyProposed)
                .alreadyAccepted(alreadyAccepted)

                .latestProposalId(latestProposal != null ? latestProposal.getId() : null)
                .latestProposalStatus(latestProposal != null
                        ? latestProposal.getStatus().name()
                        : null)
                .lastProposedAt(latestProposal != null
                        ? latestProposal.getDispatchedAt()
                        : null)

                .canSendProposal(eligibility.isCanSendProposal())
                .proposalBlockReason(eligibility.getProposalBlockReason())

                .reasons(compatibility.getReasons())
                .riskFlags(compatibility.getRiskFlags())
                .compatibilityBreakdown(compatibility.getBreakdown())

                // Phase 4: CRM Recommendation & History Metadata
                .recommendationId(rec != null ? rec.getId() : null)
                .previouslyShared(previouslyShared)
                .shareCount(shareCount)
                .lastSharedAt(lastSharedAt)
                .lastFeedbackStatus(lastFeedbackStatus)
                .hasPendingFeedback(hasPendingFeedback)
                .canReshare(canReshare)
                .reshareBlockReason(reshareBlockReason)
                .formalWorkflowLinked(formalWorkflowLinked)
                .availableActions(availableActions)

                .mutualPairId(pair != null ? pair.getId() : null)
                .mutualPairBusinessId(pair != null ? pair.getBusinessId() : null)
                .mutualState(mutualState.name())
                .mutualStateLabel(MutualInterestService.toAdminLabel(mutualState))
                .customerFamilyAuthorized(customerAuthorized)
                .candidateFamilyAuthorized(candidateAuthorized)
                .mutualInterestEligibleForFormal(mutualState == MutualInterestState.ELIGIBLE_FOR_FORMAL)
                .consentBlockReason(pair != null && mutualState != MutualInterestState.ELIGIBLE_FOR_FORMAL
                        && mutualState != MutualInterestState.FORMAL_LINKED ? pair.getLastStateReason() : null)

                .build();
    }

    private MatchSourceProfileResponse toSourceProfileResponse(
            UserProfile source,
            ParentProfile parent,
            CrmCase crmCase
    ) {
        return MatchSourceProfileResponse.builder()
                .profileId(source.getId())
                .userId(source.getUserAccount().getId())
                .crmCaseId(crmCase != null ? crmCase.getId() : null)
                .crmCaseBusinessId(crmCase != null ? crmCase.getBusinessId() : null)

                .displayId(source.getDisplayId())
                .businessId(source.getDisplayId())
                .candidateName(source.getCandidateFirstName())

                .parentName(parent != null ? parent.getParentName() : null)
                .parentPhone(parent != null ? parent.getParentPhone() : null)

                .side(source.getUserAccount().getSide() != null
                        ? source.getUserAccount().getSide().name()
                        : null)

                .age(source.getCandidateAge() != null
                        ? Integer.valueOf(source.getCandidateAge())
                        : null)

                .district(parent != null ? parent.getDistrict() : null)
                .state(parent != null ? parent.getState() : null)
                .caste(parent != null ? parent.getCaste() : null)
                .maslak(parent != null ? parent.getMaslak() : null)

                .education(source.getEducation())
                .profileStatus(source.getProfileStatus())

                .assignedEmployeeId(crmCase != null && crmCase.getAssignedEmployee() != null
                        ? crmCase.getAssignedEmployee().getId()
                        : null)

                .assignedEmployeeName(crmCase != null && crmCase.getAssignedEmployee() != null
                        ? crmCase.getAssignedEmployee().getFullName()
                        : null)

                .build();
    }

    private MatchFilterMetadataResponse defaultFilters() {
        return MatchFilterMetadataResponse.builder()
                .districts(parentProfileRepository.findDistinctDistricts())
                .states(parentProfileRepository.findDistinctStates())
                .castes(parentProfileRepository.findDistinctCastes())
                .maslak(parentProfileRepository.findDistinctMaslak())
                .education(userProfileRepository.findDistinctEducation())
                .professionTypes(userProfileRepository.findDistinctProfessionTypes())
                .familyTypes(userProfileRepository.findDistinctFamilyTypes())
                .scoreRanges(List.of(
                        ScoreRangeResponse.builder().label("Excellent 80+").min(80).max(100).build(),
                        ScoreRangeResponse.builder().label("Strong 60-79").min(60).max(79).build(),
                        ScoreRangeResponse.builder().label("Moderate 40-59").min(40).max(59).build(),
                        ScoreRangeResponse.builder().label("Low below 40").min(0).max(39).build()
                ))
                .build();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isBlank();
    }

    private boolean equalsIgnoreCase(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private boolean contains(String value, String search) {
        return value != null
                && search != null
                && value.toLowerCase().contains(search.toLowerCase());
    }

    private Comparator<MatchSuggestionResponse> getMatchSortComparator(String sort) {
        String sortValue = sort == null ? "BEST_MATCH" : sort.trim().toUpperCase();

        return switch (sortValue) {
            case "AGE_ASC" -> Comparator.comparing(
                    MatchSuggestionResponse::getAge,
                    Comparator.nullsLast(Integer::compareTo)
            );

            case "AGE_DESC" -> Comparator.comparing(
                    MatchSuggestionResponse::getAge,
                    Comparator.nullsLast(Integer::compareTo)
            ).reversed();

            case "COMPLETION_HIGH" -> Comparator.comparing(
                    MatchSuggestionResponse::getCompletionPct,
                    Comparator.nullsLast(Integer::compareTo)
            ).reversed();

            case "VERIFIED_FIRST" -> Comparator
                    .comparing(MatchSuggestionResponse::isVerified)
                    .reversed()
                    .thenComparing(
                            MatchSuggestionResponse::getCompatibilityScore,
                            Comparator.nullsLast(Integer::compareTo)
                    )
                    .reversed();

            case "DISTRICT_MATCH_FIRST" -> Comparator
                    .comparing((MatchSuggestionResponse m) -> m.getCompatibilityBreakdown() != null
                            && m.getCompatibilityBreakdown().get("district") != null
                            && m.getCompatibilityBreakdown().get("district").isMatched())
                    .reversed()
                    .thenComparing(
                            MatchSuggestionResponse::getCompatibilityScore,
                            Comparator.nullsLast(Integer::compareTo)
                    )
                    .reversed();

            case "NEWEST", "RECENTLY_ACTIVE" -> Comparator.comparing(
                    MatchSuggestionResponse::getProfileId,
                    Comparator.nullsLast(UUID::compareTo)
            ).reversed();

            case "SCORE_HIGH", "BEST_MATCH" -> Comparator.comparing(
                    MatchSuggestionResponse::getCompatibilityScore,
                    Comparator.nullsLast(Integer::compareTo)
            ).reversed();

            default -> Comparator.comparing(
                    MatchSuggestionResponse::getCompatibilityScore,
                    Comparator.nullsLast(Integer::compareTo)
            ).reversed();
        };
    }
}
