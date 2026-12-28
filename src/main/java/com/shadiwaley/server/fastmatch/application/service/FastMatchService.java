package com.shadiwaley.server.fastmatch.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.application.service.PhotoPrivacyGateService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.recommendation.application.service.CrmRecommendationService;
import com.shadiwaley.server.crm.recommendation.dto.ConfirmManualSendRequest;
import com.shadiwaley.server.crm.recommendation.dto.ConfirmManualSendResponse;
import com.shadiwaley.server.crm.recommendation.dto.PrepareRecommendationRequest;
import com.shadiwaley.server.crm.recommendation.dto.RecommendationPreparationResponse;
import com.shadiwaley.server.crm.recommendation.infrastructure.repository.CrmMatchRecommendationRepository;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.fastmatch.domain.CrmMatchShortlistStatus;
import com.shadiwaley.server.fastmatch.dto.request.FastMatchShareRequest;
import com.shadiwaley.server.fastmatch.dto.request.RecordMutualInterestShortcutRequest;
import com.shadiwaley.server.fastmatch.dto.request.RecordPairWaliConsentRequest;
import com.shadiwaley.server.fastmatch.dto.request.ToggleShortlistRequest;
import com.shadiwaley.server.fastmatch.dto.response.*;
import com.shadiwaley.server.fastmatch.infrastructure.entity.CrmMatchShortlist;
import com.shadiwaley.server.fastmatch.infrastructure.repository.CrmMatchShortlistRepository;
import com.shadiwaley.server.fastmatch.infrastructure.repository.FastMatchQueryRepository;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.dto.MutualInterestPairResponse;
import com.shadiwaley.server.mutualinterest.dto.RecordCrmMutualDecisionRequest;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.preferences.infrastructure.entity.UserPreferences;
import com.shadiwaley.server.preferences.infrastructure.repository.UserPreferencesRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class FastMatchService {

    private static final List<CrmCaseStatus> ACTIVE_CASE_STATUSES = List.of(
            CrmCaseStatus.OPEN,
            CrmCaseStatus.IN_PROGRESS,
            CrmCaseStatus.WAITING_FOR_FAMILY,
            CrmCaseStatus.WAITING_FOR_INTERNAL_REVIEW
    );

    private final FastMatchQueryRepository queryRepository;
    private final CrmMatchShortlistRepository shortlistRepository;
    private final UserProfileRepository userProfileRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final UserPreferencesRepository userPreferencesRepository;
    private final CrmCaseRepository crmCaseRepository;
    private final ProposalRepository proposalRepository;
    private final RishtaRequestRepository rishtaRequestRepository;
    private final CrmMatchRecommendationRepository recommendationRepository;
    private final ProfileAvailabilityService profileAvailabilityService;
    private final PhotoPrivacyGateService photoPrivacyGateService;
    private final FamilyConsentService familyConsentService;
    private final MutualInterestService mutualInterestService;
    private final CrmRecommendationService crmRecommendationService;
    private final UserSafetyService userSafetyService;
    private final RishtaPipelinePermissionService permissionService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<FastMatchFamilyOptionResponse> listFamilies(String search, int limit) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        UUID scopedEmployeeId = permissionService.isPortfolioWideViewer(actor) ? null : actor.getId();
        return queryRepository.findFamiliesForAgent(scopedEmployeeId, search, limit).stream()
                .map(row -> FastMatchFamilyOptionResponse.builder()
                        .crmCaseId(row.crmCaseId())
                        .crmCaseBusinessId(row.crmCaseBusinessId())
                        .profileId(row.profileId())
                        .profileDisplayId(row.profileDisplayId())
                        .userId(row.userId())
                        .candidateName(row.candidateName())
                        .side(row.side())
                        .age(row.age())
                        .district(row.district())
                        .state(row.state())
                        .maslak(row.maslak())
                        .education(row.education())
                        .caseStage(row.caseStage())
                        .caseStatus(row.caseStatus())
                        .assignedEmployeeId(row.assignedEmployeeId())
                        .assignedEmployeeName(row.assignedEmployeeName())
                        .lockedInConfirmedRishta(row.lockedInConfirmedRishta())
                        .shortlistCount(row.shortlistCount())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public FastMatchPageResponse getSuggestions(
            UUID customerProfileId,
            String search,
            String district,
            String maslak,
            String education,
            Integer minAge,
            Integer maxAge,
            Boolean verifiedOnly,
            Boolean shortlistedOnly,
            int page,
            int size
    ) {
        UserProfile source = userProfileRepository.findById(customerProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Source profile not found"));

        CrmCase crmCase = resolveCase(source);
        assertCanAccessFamily(source, crmCase, true);

        ParentProfile sourceParent = source.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(source.getUserAccount().getId()).orElse(null)
                : null;
        UserPreferences prefs = userPreferencesRepository.findByUserProfileId(source.getId()).orElse(null);

        boolean sourceLocked = !profileAvailabilityService.isProfileAvailable(source.getId());
        long shortlistCount = shortlistRepository.countByCustomerProfileIdAndStatus(source.getId(), CrmMatchShortlistStatus.SHORTLISTED);

        FastMatchFamilyOptionResponse familyDto = FastMatchFamilyOptionResponse.builder()
                .crmCaseId(crmCase != null ? crmCase.getId() : null)
                .crmCaseBusinessId(crmCase != null ? crmCase.getBusinessId() : null)
                .profileId(source.getId())
                .profileDisplayId(source.getDisplayId())
                .userId(source.getUserAccount() != null ? source.getUserAccount().getId() : null)
                .candidateName(source.getCandidateFirstName())
                .side(source.getUserAccount() != null && source.getUserAccount().getSide() != null
                        ? source.getUserAccount().getSide().name() : null)
                .age(source.getCandidateAge() != null ? Integer.valueOf(source.getCandidateAge()) : null)
                .district(sourceParent != null ? sourceParent.getDistrict() : null)
                .state(sourceParent != null ? sourceParent.getState() : null)
                .maslak(sourceParent != null ? sourceParent.getMaslak() : null)
                .education(source.getEducation())
                .caseStage(crmCase != null && crmCase.getStage() != null ? crmCase.getStage().name() : null)
                .caseStatus(crmCase != null && crmCase.getStatus() != null ? crmCase.getStatus().name() : null)
                .assignedEmployeeId(crmCase != null && crmCase.getAssignedEmployee() != null
                        ? crmCase.getAssignedEmployee().getId() : null)
                .assignedEmployeeName(crmCase != null && crmCase.getAssignedEmployee() != null
                        ? crmCase.getAssignedEmployee().getFullName() : null)
                .lockedInConfirmedRishta(sourceLocked)
                .shortlistCount(shortlistCount)
                .build();

        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 50);

        if (sourceLocked || source.getUserAccount() == null || source.getUserAccount().getSide() == null) {
            return FastMatchPageResponse.builder()
                    .sourceFamily(familyDto)
                    .items(List.of())
                    .page(safePage)
                    .size(safeSize)
                    .totalElements(0)
                    .totalPages(0)
                    .last(true)
                    .build();
        }

        FastMatchQueryRepository.RankedCandidatePage ranked = queryRepository.findRankedSuggestions(
                source.getId(),
                source.getUserAccount().getId(),
                source.getUserAccount().getSide().name(),
                source.getCandidateAge() != null ? Integer.valueOf(source.getCandidateAge()) : null,
                sourceParent != null ? sourceParent.getDistrict() : null,
                sourceParent != null ? sourceParent.getState() : null,
                sourceParent != null ? sourceParent.getMaslak() : null,
                sourceParent != null ? sourceParent.getCaste() : null,
                source.getEducation(),
                prefs != null && prefs.getMinAge() != null ? Integer.valueOf(prefs.getMinAge()) : null,
                prefs != null && prefs.getMaxAge() != null ? Integer.valueOf(prefs.getMaxAge()) : null,
                prefs != null ? prefs.getPreferredDistrict() : null,
                prefs != null ? prefs.getPreferredState() : null,
                prefs != null ? prefs.getPreferredMaslak() : null,
                prefs != null ? prefs.getPreferredCaste() : null,
                prefs != null ? prefs.getPreferredEducation() : null,
                prefs != null ? prefs.getPreferredFamilyType() : null,
                search,
                district,
                maslak,
                education,
                minAge,
                maxAge,
                verifiedOnly,
                shortlistedOnly,
                safePage,
                safeSize
        );

        List<UUID> candidateIds = ranked.rows().stream().map(FastMatchQueryRepository.RankedCandidateRow::profileId).toList();
        Map<UUID, UserProfile> candidateMap = new HashMap<>();
        if (!candidateIds.isEmpty()) {
            for (UserProfile p : userProfileRepository.findAllById(candidateIds)) {
                candidateMap.put(p.getId(), p);
            }
        }

        List<FastMatchCandidateResponse> items = new ArrayList<>(ranked.rows().size());
        for (FastMatchQueryRepository.RankedCandidateRow row : ranked.rows()) {
            UserProfile candidate = candidateMap.get(row.profileId());
            List<String> reasons = buildReasons(row, prefs);
            String whyThisMatch = reasons.isEmpty() ? "Eligible opposite-side match" : String.join(" · ", reasons);

            boolean customerWaliAuthorized = familyConsentService.hasActiveAuthorizationForPair(source, row.profileId());
            boolean candidateWaliAuthorized = candidate != null
                    && familyConsentService.hasActiveAuthorizationForPair(candidate, source.getId());

            PhotoPrivacyGateService.PhotoGateDecision photoGate = candidate != null
                    ? photoPrivacyGateService.evaluatePhotoSharing(source, candidate)
                    : PhotoPrivacyGateService.PhotoGateDecision.blocked("Candidate profile unavailable");

            MutualInterestState stateEnum = parseMutualState(row.mutualState());

            items.add(FastMatchCandidateResponse.builder()
                    .profileId(row.profileId())
                    .userId(row.userId())
                    .displayId(row.displayId())
                    .candidateName(row.candidateName())
                    .parentName(row.parentName())
                    .parentPhone(row.parentPhone())
                    .side(row.side())
                    .age(row.age())
                    .district(row.district())
                    .state(row.state())
                    .caste(row.caste())
                    .maslak(row.maslak())
                    .education(row.education())
                    .professionType(row.professionType())
                    .professionTitle(row.professionTitle())
                    .familyType(row.familyType())
                    .profileStatus(row.profileStatus())
                    .verified("VERIFIED".equalsIgnoreCase(row.profileStatus()))
                    .completionPct(row.completionPct())
                    .compatibilityScore(row.score())
                    .matchGrade(scoreGrade(row.score()))
                    .whyThisMatch(whyThisMatch)
                    .reasons(reasons)
                    .shortlisted(row.shortlisted())
                    .shortlistId(row.shortlistId())
                    .recommendationId(row.recommendationId())
                    .shareCount(row.shareCount() != null ? row.shareCount() : 0)
                    .lastFeedbackStatus(row.lastFeedbackStatus())
                    .mutualPairId(row.mutualPairId())
                    .mutualPairBusinessId(row.mutualPairBusinessId())
                    .mutualState(stateEnum.name())
                    .mutualStateLabel(MutualInterestService.toAdminLabel(stateEnum))
                    .customerWaliAuthorized(customerWaliAuthorized)
                    .candidateWaliAuthorized(candidateWaliAuthorized)
                    .hasProfilePhoto(photoGate.photoMediaId() != null || photoGate.allowed()
                            || (photoGate.blockedReason() != null && !photoGate.blockedReason().startsWith("No uploaded profile photo")))
                    .photoShareAllowed(photoGate.allowed())
                    .photoBlockedReason(photoGate.blockedReason())
                    .build());
        }

        int totalPages = (int) Math.ceil((double) ranked.total() / (double) safeSize);
        return FastMatchPageResponse.builder()
                .sourceFamily(familyDto)
                .items(items)
                .page(safePage)
                .size(safeSize)
                .totalElements(ranked.total())
                .totalPages(totalPages)
                .last(totalPages == 0 || safePage >= totalPages - 1)
                .build();
    }

    @Transactional
    public ShortlistItemResponse addToShortlist(ToggleShortlistRequest request) {
        EmployeeAccount actor = assertCanMutate();

        UserProfile customer = userProfileRepository.findById(request.getCustomerProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Customer profile not found"));
        UserProfile candidate = userProfileRepository.findById(request.getCandidateProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Candidate profile not found"));

        if (customer.getId().equals(candidate.getId())) {
            throw new IllegalArgumentException("Customer and candidate profiles must differ");
        }

        CrmCase crmCase = request.getCrmCaseId() != null
                ? crmCaseRepository.findById(request.getCrmCaseId())
                        .orElseThrow(() -> new EntityNotFoundException("CRM case not found"))
                : resolveCase(customer);

        assertCanAccessFamily(customer, crmCase, false);

        profileAvailabilityService.assertProfilesAvailableForMatchmaking(customer.getId(), candidate.getId(), false);

        if (customer.getUserAccount() != null && candidate.getUserAccount() != null
                && userSafetyService.isBlockedBetween(customer.getUserAccount().getId(), candidate.getUserAccount().getId())) {
            throw new LifecycleConflictException("RELATIONSHIP_BLOCKED", "Cannot shortlist because a safety block exists between families.");
        }

        if (familyConsentService.isConsentWithdrawnForProfile(customer)
                || familyConsentService.isConsentWithdrawnForProfile(candidate)
                || familyConsentService.isConsentWithdrawnBetween(customer.getId(), candidate.getId())) {
            throw new LifecycleConflictException("CONSENT_WITHDRAWN", "Cannot shortlist because family/guardian consent has been withdrawn.");
        }

        if (proposalRepository.existsAnyByProfilePair(customer.getId(), candidate.getId())) {
            throw new LifecycleConflictException("PROPOSAL_ALREADY_EXISTS", "A formal proposal already exists for this pair.");
        }

        if (rishtaRequestRepository.existsActiveByProfilePair(
                customer.getId(), candidate.getId(), List.of(RishtaRequestStatus.PENDING, RishtaRequestStatus.ACCEPTED))) {
            throw new LifecycleConflictException("RISHTA_REQUEST_EXISTS", "An active rishta request already exists for this pair.");
        }

        int computedScore = computeQuickScore(customer, candidate);
        String whyThisMatch = computeQuickReason(customer, candidate);

        CrmMatchShortlist entity = shortlistRepository
                .findByCustomerProfileIdAndCandidateProfileId(customer.getId(), candidate.getId())
                .orElseGet(CrmMatchShortlist::new);

        entity.setCustomerProfile(customer);
        entity.setCandidateProfile(candidate);
        entity.setPairKey(CanonicalPairKey.pairKey(customer.getId(), candidate.getId()));
        entity.setCrmCase(crmCase);
        entity.setAddedByEmployee(actor);
        entity.setAddedByName(actor.getFullName());
        entity.setStatus(CrmMatchShortlistStatus.SHORTLISTED);
        entity.setMatchScore(computedScore);
        entity.setWhyThisMatch(whyThisMatch);
        if (request.getNote() != null && !request.getNote().isBlank()) {
            entity.setNote(request.getNote().trim());
        }
        entity.setRemovedAt(null);
        recommendationRepository.findByCustomerProfileIdAndCandidateProfileId(customer.getId(), candidate.getId())
                .ifPresent(entity::setRecommendation);

        CrmMatchShortlist saved = shortlistRepository.saveAndFlush(entity);

        auditLogService.record(
                AuditAction.MATCH_SHORTLISTED,
                AuditEntityType.USER_PROFILE,
                customer.getId(),
                "Shortlisted candidate " + candidate.getDisplayId() + " for " + customer.getDisplayId()
        );

        return toShortlistItemResponse(saved);
    }

    @Transactional
    public void removeFromShortlist(UUID shortlistId) {
        assertCanMutate();
        CrmMatchShortlist entity = shortlistRepository.findById(shortlistId)
                .orElseThrow(() -> new EntityNotFoundException("Shortlist item not found"));
        assertCanAccessFamily(entity.getCustomerProfile(), entity.getCrmCase(), false);

        if (entity.getStatus() == CrmMatchShortlistStatus.REMOVED) {
            return;
        }
        entity.setStatus(CrmMatchShortlistStatus.REMOVED);
        entity.setRemovedAt(Instant.now());
        shortlistRepository.saveAndFlush(entity);

        auditLogService.record(
                AuditAction.MATCH_SHORTLIST_REMOVED,
                AuditEntityType.USER_PROFILE,
                entity.getCustomerProfile().getId(),
                "Removed candidate " + entity.getCandidateProfile().getDisplayId()
                        + " from shortlist for " + entity.getCustomerProfile().getDisplayId()
        );
    }

    @Transactional
    public void removePairFromShortlist(UUID customerProfileId, UUID candidateProfileId) {
        shortlistRepository.findByCustomerProfileIdAndCandidateProfileId(customerProfileId, candidateProfileId)
                .ifPresent(item -> removeFromShortlist(item.getId()));
    }

    @Transactional(readOnly = true)
    public ShortlistPageResponse getShortlist(UUID customerProfileId, String search, int page, int size) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        UUID scopedEmployeeId = permissionService.isPortfolioWideViewer(actor) ? null : actor.getId();
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 50);

        FastMatchQueryRepository.ShortlistPage paged = queryRepository.findShortlist(
                scopedEmployeeId, customerProfileId, search, safePage, safeSize
        );

        List<UUID> profileIds = new ArrayList<>();
        for (FastMatchQueryRepository.ShortlistRow r : paged.rows()) {
            profileIds.add(r.customerProfileId());
            profileIds.add(r.candidateProfileId());
        }
        Map<UUID, UserProfile> profileMap = new HashMap<>();
        if (!profileIds.isEmpty()) {
            for (UserProfile p : userProfileRepository.findAllById(profileIds)) {
                profileMap.put(p.getId(), p);
            }
        }

        List<ShortlistItemResponse> items = new ArrayList<>(paged.rows().size());
        for (FastMatchQueryRepository.ShortlistRow r : paged.rows()) {
            UserProfile cust = profileMap.get(r.customerProfileId());
            UserProfile cand = profileMap.get(r.candidateProfileId());
            boolean custAuth = cust != null && familyConsentService.hasActiveAuthorizationForPair(cust, r.candidateProfileId());
            boolean candAuth = cand != null && familyConsentService.hasActiveAuthorizationForPair(cand, r.customerProfileId());
            PhotoPrivacyGateService.PhotoGateDecision photo = (cust != null && cand != null)
                    ? photoPrivacyGateService.evaluatePhotoSharing(cust, cand)
                    : PhotoPrivacyGateService.PhotoGateDecision.blocked("Unavailable");
            MutualInterestState stateEnum = parseMutualState(r.mutualState());

            items.add(ShortlistItemResponse.builder()
                    .shortlistId(r.shortlistId())
                    .customerProfileId(r.customerProfileId())
                    .customerDisplayId(r.customerDisplayId())
                    .customerName(r.customerName())
                    .candidateProfileId(r.candidateProfileId())
                    .candidateDisplayId(r.candidateDisplayId())
                    .candidateName(r.candidateName())
                    .candidateAge(r.candidateAge())
                    .candidateDistrict(r.candidateDistrict())
                    .candidateMaslak(r.candidateMaslak())
                    .candidateEducation(r.candidateEducation())
                    .crmCaseId(r.crmCaseId())
                    .crmCaseBusinessId(r.crmCaseBusinessId())
                    .lifecyclePhase("MATCHING")
                    .status(r.status())
                    .matchScore(r.matchScore())
                    .whyThisMatch(r.whyThisMatch())
                    .note(r.note())
                    .addedByName(r.addedByName())
                    .createdAt(r.createdAt())
                    .updatedAt(r.updatedAt())
                    .recommendationId(r.recommendationId())
                    .shareCount(r.shareCount() != null ? r.shareCount() : 0)
                    .mutualState(stateEnum.name())
                    .mutualStateLabel(MutualInterestService.toAdminLabel(stateEnum))
                    .customerWaliAuthorized(custAuth)
                    .candidateWaliAuthorized(candAuth)
                    .photoShareAllowed(photo.allowed())
                    .photoBlockedReason(photo.blockedReason())
                    .build());
        }

        int totalPages = (int) Math.ceil((double) paged.total() / (double) safeSize);
        return ShortlistPageResponse.builder()
                .items(items)
                .page(safePage)
                .size(safeSize)
                .totalElements(paged.total())
                .totalPages(totalPages)
                .last(totalPages == 0 || safePage >= totalPages - 1)
                .build();
    }

    @Transactional
    public FastMatchShareResponse shareOnWhatsApp(FastMatchShareRequest request) {
        assertCanMutate();

        UserProfile customer = userProfileRepository.findById(request.getCustomerProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Customer profile not found"));
        UserProfile candidate = userProfileRepository.findById(request.getCandidateProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Candidate profile not found"));

        profileAvailabilityService.assertProfilesAvailableForMatchmaking(customer.getId(), candidate.getId(), false);

        PrepareRecommendationRequest prepReq = PrepareRecommendationRequest.builder()
                .customerProfileId(customer.getId())
                .candidateProfileId(candidate.getId())
                .crmCaseId(request.getCrmCaseId())
                .customIntroduction(request.getCustomIntroduction())
                .build();

        RecommendationPreparationResponse prep = crmRecommendationService.prepareRecommendation(prepReq);

        boolean confirmed = Boolean.TRUE.equals(request.getConfirmSendImmediately());
        int shareCount = 0;
        if (confirmed) {
            ConfirmManualSendResponse confirmRes = crmRecommendationService.confirmManualSend(
                    prep.getRecommendationId(),
                    ConfirmManualSendRequest.builder()
                            .shareAttemptId(prep.getShareAttemptId())
                            .confirmedMessageSnapshot(prep.getPreparedMessage())
                            .internalNotes("Shared via CRM Fast Match-Finding")
                            .build()
            );
            shareCount = confirmRes.getShareCount();
        }

        shortlistRepository.findByCustomerProfileIdAndCandidateProfileId(customer.getId(), candidate.getId())
                .ifPresent(sl -> recommendationRepository.findById(prep.getRecommendationId()).ifPresent(rec -> {
                    sl.setRecommendation(rec);
                    shortlistRepository.save(sl);
                }));

        String phone = customer.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(customer.getUserAccount().getId())
                        .map(ParentProfile::getParentPhone).orElse(null)
                : null;
        String whatsappUrl = buildWhatsappUrl(phone, prep.getPreparedMessage());

        auditLogService.record(
                AuditAction.FAST_MATCH_SHARED_WHATSAPP,
                AuditEntityType.USER_PROFILE,
                customer.getId(),
                "Fast match shared candidate " + candidate.getDisplayId() + " to " + customer.getDisplayId()
                        + " (photoIncluded=" + prep.isPhotoAuthorized() + ")"
        );

        return FastMatchShareResponse.builder()
                .recommendationId(prep.getRecommendationId())
                .recommendationBusinessId(prep.getRecommendationBusinessId())
                .shareAttemptId(prep.getShareAttemptId())
                .shareText(prep.getPreparedMessage())
                .whatsappLaunchUrl(whatsappUrl)
                .photoIncluded(prep.isPhotoAuthorized())
                .photoBlockedReason(prep.getPhotoOmissionReason())
                .shareConfirmed(confirmed)
                .shareCount(shareCount)
                .build();
    }

    @Transactional
    public PairWaliConsentShortcutResponse recordWaliConsent(RecordPairWaliConsentRequest request) {
        EmployeeAccount actor = assertCanMutate();

        familyConsentService.validateFullStructuredWaliEvidence(
                request.getGuardianName(),
                request.getGuardianRelation(),
                request.getAuthorizationSource(),
                request.getEvidenceReference(),
                request.getAuthorizedAt()
        );

        UserProfile authorizing = userProfileRepository.findById(request.getAuthorizingProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Authorizing profile not found"));
        UserProfile counterparty = userProfileRepository.findById(request.getCounterpartyProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Counterparty profile not found"));

        assertCanAccessPair(authorizing, counterparty);

        FamilyConsentAuthorization auth = familyConsentService.recordCrmAssistedAuthorization(
                authorizing,
                counterparty,
                actor,
                Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                request.getGuardianName().trim(),
                request.getGuardianRelation(),
                request.getAuthorizationSource(),
                request.getEvidenceReference().trim(),
                request.getConsentScope() != null && !request.getConsentScope().isBlank()
                        ? request.getConsentScope() : "FAST_MATCH_PAIR_WALI_CONSENT",
                AuthorizedActionType.EXPRESS_INTEREST,
                request.getAuthorizedAt(),
                null,
                request.getRecommendationId() != null
                        ? recommendationRepository.findById(request.getRecommendationId()).orElse(null)
                        : null,
                null
        );

        auditLogService.record(
                AuditAction.FAST_MATCH_WALI_CONSENT_RECORDED,
                AuditEntityType.USER_PROFILE,
                authorizing.getId(),
                "Wali consent recorded for " + authorizing.getDisplayId() + " with " + counterparty.getDisplayId()
                        + " (" + auth.getBusinessId() + ", source=" + auth.getEvidenceSource()
                        + ", guardian=" + auth.getGuardianName() + "/" + auth.getGuardianRelation()
                        + ", authorizedAt=" + auth.getAuthorizedAt() + ")"
        );

        MutualInterestPairResponse pair = mutualInterestService.getAdminPairView(authorizing.getId(), counterparty.getId());
        boolean authFlag = familyConsentService.hasActiveAuthorizationForPair(authorizing, counterparty.getId());
        boolean counterFlag = familyConsentService.hasActiveAuthorizationForPair(counterparty, authorizing.getId());

        return PairWaliConsentShortcutResponse.builder()
                .authorizationId(auth.getId())
                .authorizationBusinessId(auth.getBusinessId())
                .authorizingProfileId(authorizing.getId())
                .counterpartyProfileId(counterparty.getId())
                .verificationMode(auth.getVerificationMode().name())
                .evidenceSource(auth.getEvidenceSource().name())
                .evidenceReference(auth.getEvidenceReference())
                .authorizedAt(auth.getAuthorizedAt())
                .customerWaliAuthorized(authFlag)
                .candidateWaliAuthorized(counterFlag)
                .mutualState(pair != null && pair.getMutualState() != null ? pair.getMutualState().name() : MutualInterestState.NO_INTEREST.name())
                .mutualStateLabel(pair != null ? pair.getMutualStateLabel() : null)
                .build();
    }

    @Transactional
    public MutualInterestPairResponse recordMutualInterest(RecordMutualInterestShortcutRequest request) {
        assertCanMutate();

        if (request.getAuthorizingProfileId().equals(request.getCandidateProfileId())) {
            throw new IllegalArgumentException("Authorizing side and candidate side must differ; record each family separately.");
        }
        familyConsentService.validatePerSideEvidenceAndTimestamp(
                request.getAuthorizationSource(),
                request.getEvidenceReference(),
                request.getAuthorizedAt()
        );

        RecordCrmMutualDecisionRequest forward = new RecordCrmMutualDecisionRequest();
        forward.setAuthorizingProfileId(request.getAuthorizingProfileId());
        forward.setCandidateProfileId(request.getCandidateProfileId());
        forward.setCrmCaseId(request.getCrmCaseId());
        forward.setRecommendationId(request.getRecommendationId());
        forward.setDecision(request.getDecision());
        forward.setWaliAuthorizationConfirmed(request.isWaliAuthorizationConfirmed());
        forward.setGuardianName(request.getGuardianName());
        forward.setGuardianRelation(request.getGuardianRelation());
        forward.setAuthorizationSource(request.getAuthorizationSource());
        forward.setEvidenceReference(request.getEvidenceReference().trim());
        forward.setAuthorizedAt(request.getAuthorizedAt());
        forward.setConsentScope("FAST_MATCH_MUTUAL_INTEREST");
        forward.setReason(request.getReason());
        return mutualInterestService.recordCrmDecision(forward);
    }

    private EmployeeAccount assertCanMutate() {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (permissionService.isOpsManager(actor)) {
            throw new AccessDeniedException("OPS_MANAGER has read-only access to Fast Match-Finding");
        }
        if (!permissionService.isAdmin(actor) && actor.getRole() != EmployeeRole.CRM_AGENT) {
            throw new AccessDeniedException("Access denied");
        }
        return actor;
    }

    private void assertCanAccessFamily(UserProfile family, CrmCase crmCase, boolean readOnlyAllowed) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (permissionService.isAdmin(actor)) {
            return;
        }
        if (permissionService.isOpsManager(actor)) {
            if (readOnlyAllowed) return;
            throw new AccessDeniedException("OPS_MANAGER has read-only access");
        }
        if (actor.getRole() != EmployeeRole.CRM_AGENT) {
            throw new AccessDeniedException("Access denied");
        }
        if (crmCase != null && crmCase.getAssignedEmployee() != null
                && crmCase.getAssignedEmployee().getId().equals(actor.getId())) {
            return;
        }
        if (family.getUserAccount() != null) {
            boolean owns = crmCaseRepository
                    .findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(family.getUserAccount().getId(), ACTIVE_CASE_STATUSES)
                    .map(c -> c.getAssignedEmployee() != null && c.getAssignedEmployee().getId().equals(actor.getId()))
                    .orElse(false);
            if (owns) return;
        }
        throw new AccessDeniedException("Family is outside your assigned portfolio");
    }

    private void assertCanAccessPair(UserProfile profileA, UserProfile profileB) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (permissionService.isAdmin(actor)) return;
        if (actor.getRole() != EmployeeRole.CRM_AGENT) {
            throw new AccessDeniedException("Access denied");
        }
        boolean ownsA = profileA.getUserAccount() != null && crmCaseRepository
                .findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(profileA.getUserAccount().getId(), ACTIVE_CASE_STATUSES)
                .map(c -> c.getAssignedEmployee() != null && c.getAssignedEmployee().getId().equals(actor.getId()))
                .orElse(false);
        boolean ownsB = profileB.getUserAccount() != null && crmCaseRepository
                .findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(profileB.getUserAccount().getId(), ACTIVE_CASE_STATUSES)
                .map(c -> c.getAssignedEmployee() != null && c.getAssignedEmployee().getId().equals(actor.getId()))
                .orElse(false);
        if (!ownsA && !ownsB) {
            throw new AccessDeniedException("Pair is outside your assigned portfolio");
        }
    }

    private CrmCase resolveCase(UserProfile profile) {
        if (profile == null || profile.getUserAccount() == null) return null;
        return crmCaseRepository
                .findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(profile.getUserAccount().getId(), ACTIVE_CASE_STATUSES)
                .orElseGet(() -> crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(profile.getUserAccount().getId()).orElse(null));
    }

    private List<String> buildReasons(FastMatchQueryRepository.RankedCandidateRow row, UserPreferences prefs) {
        if (prefs == null) {
            return List.of();
        }
        List<String> list = new ArrayList<>();
        if (row.districtMatched() && eq(prefs.getPreferredDistrict(), row.district())) {
            list.add("Preferred district (" + row.district() + ")");
        }
        if (row.maslakMatched() && eq(prefs.getPreferredMaslak(), row.maslak())) {
            list.add("Preferred maslak (" + row.maslak() + ")");
        }
        if (row.agePrefMatched() && row.age() != null && prefs.getMinAge() != null && prefs.getMaxAge() != null) {
            list.add("Age fits preference (" + row.age() + ")");
        }
        if (row.educationMatched() && eq(prefs.getPreferredEducation(), row.education())) {
            list.add("Preferred education (" + row.education() + ")");
        }
        if (row.casteMatched() && eq(prefs.getPreferredCaste(), row.caste())) {
            list.add("Preferred community (" + row.caste() + ")");
        }
        if (row.familyTypeMatched() && eq(prefs.getPreferredFamilyType(), row.familyType())) {
            list.add("Preferred family type (" + row.familyType() + ")");
        }
        return list;
    }

    private int computeQuickScore(UserProfile customer, UserProfile candidate) {
        ParentProfile tp = candidate.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(candidate.getUserAccount().getId()).orElse(null) : null;
        UserPreferences prefs = userPreferencesRepository.findByUserProfileId(customer.getId()).orElse(null);

        if (prefs == null) {
            return 0;
        }
        int s = 0;
        if (prefs.getMinAge() != null && prefs.getMaxAge() != null && candidate.getCandidateAge() != null
                && candidate.getCandidateAge() >= prefs.getMinAge() && candidate.getCandidateAge() <= prefs.getMaxAge()) {
            s += 25;
        }
        if (tp != null && eq(prefs.getPreferredDistrict(), tp.getDistrict())) s += 20;
        if (tp != null && eq(prefs.getPreferredMaslak(), tp.getMaslak())) s += 20;
        if (eq(prefs.getPreferredEducation(), candidate.getEducation())) s += 15;
        if (tp != null && eq(prefs.getPreferredCaste(), tp.getCaste())) s += 10;
        if (eq(prefs.getPreferredFamilyType(), candidate.getFamilyType())) s += 5;
        if (tp != null && eq(prefs.getPreferredState(), tp.getState())) s += 5;
        return Math.min(100, s);
    }

    private String computeQuickReason(UserProfile customer, UserProfile candidate) {
        ParentProfile tp = candidate.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(candidate.getUserAccount().getId()).orElse(null) : null;
        UserPreferences prefs = userPreferencesRepository.findByUserProfileId(customer.getId()).orElse(null);
        List<String> reasons = new ArrayList<>();
        if (prefs != null) {
            if (tp != null && eq(prefs.getPreferredDistrict(), tp.getDistrict())) reasons.add("Preferred district (" + tp.getDistrict() + ")");
            if (tp != null && eq(prefs.getPreferredMaslak(), tp.getMaslak())) reasons.add("Preferred maslak (" + tp.getMaslak() + ")");
            if (prefs.getMinAge() != null && prefs.getMaxAge() != null && candidate.getCandidateAge() != null
                    && candidate.getCandidateAge() >= prefs.getMinAge() && candidate.getCandidateAge() <= prefs.getMaxAge()) {
                reasons.add("Age fits preference (" + candidate.getCandidateAge() + ")");
            }
            if (eq(prefs.getPreferredEducation(), candidate.getEducation())) {
                reasons.add("Preferred education (" + candidate.getEducation() + ")");
            }
            if (tp != null && eq(prefs.getPreferredCaste(), tp.getCaste())) {
                reasons.add("Preferred community (" + tp.getCaste() + ")");
            }
        }
        return reasons.isEmpty() ? "Eligible opposite-side match" : String.join(" · ", reasons);
    }

    private ShortlistItemResponse toShortlistItemResponse(CrmMatchShortlist s) {
        UserProfile cust = s.getCustomerProfile();
        UserProfile cand = s.getCandidateProfile();
        ParentProfile candParent = cand.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(cand.getUserAccount().getId()).orElse(null) : null;
        MutualInterestPairResponse pair = mutualInterestService.getAdminPairView(cust.getId(), cand.getId());
        PhotoPrivacyGateService.PhotoGateDecision photo = photoPrivacyGateService.evaluatePhotoSharing(cust, cand);
        return ShortlistItemResponse.builder()
                .shortlistId(s.getId())
                .customerProfileId(cust.getId())
                .customerDisplayId(cust.getDisplayId())
                .customerName(cust.getCandidateFirstName())
                .candidateProfileId(cand.getId())
                .candidateDisplayId(cand.getDisplayId())
                .candidateName(cand.getCandidateFirstName())
                .candidateAge(cand.getCandidateAge() != null ? Integer.valueOf(cand.getCandidateAge()) : null)
                .candidateDistrict(candParent != null ? candParent.getDistrict() : null)
                .candidateMaslak(candParent != null ? candParent.getMaslak() : null)
                .candidateEducation(cand.getEducation())
                .crmCaseId(s.getCrmCase() != null ? s.getCrmCase().getId() : null)
                .crmCaseBusinessId(s.getCrmCase() != null ? s.getCrmCase().getBusinessId() : null)
                .lifecyclePhase("MATCHING")
                .status(s.getStatus().name())
                .matchScore(s.getMatchScore())
                .whyThisMatch(s.getWhyThisMatch())
                .note(s.getNote())
                .addedByName(s.getAddedByName())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .recommendationId(s.getRecommendation() != null ? s.getRecommendation().getId() : null)
                .shareCount(s.getRecommendation() != null ? s.getRecommendation().getShareCount() : 0)
                .mutualState(pair != null && pair.getMutualState() != null ? pair.getMutualState().name() : MutualInterestState.NO_INTEREST.name())
                .mutualStateLabel(pair != null ? pair.getMutualStateLabel() : null)
                .customerWaliAuthorized(familyConsentService.hasActiveAuthorizationForPair(cust, cand.getId()))
                .candidateWaliAuthorized(familyConsentService.hasActiveAuthorizationForPair(cand, cust.getId()))
                .photoShareAllowed(photo.allowed())
                .photoBlockedReason(photo.blockedReason())
                .build();
    }

    private String buildWhatsappUrl(String phone, String message) {
        String encoded = URLEncoder.encode(message != null ? message : "", StandardCharsets.UTF_8);
        String digits = phone != null ? phone.replaceAll("[^0-9]", "") : "";
        if (digits.length() == 10) {
            digits = "91" + digits;
        }
        return digits.isBlank()
                ? "https://wa.me/?text=" + encoded
                : "https://wa.me/" + digits + "?text=" + encoded;
    }

    private static boolean eq(String a, String b) {
        return a != null && b != null && !a.isBlank() && a.trim().equalsIgnoreCase(b.trim());
    }

    private static String scoreGrade(int score) {
        if (score >= 75) return "Top Match";
        if (score >= 50) return "Strong Match";
        if (score >= 25) return "Good Match";
        return "Basic Match";
    }

    private static MutualInterestState parseMutualState(String raw) {
        if (raw == null || raw.isBlank()) return MutualInterestState.NO_INTEREST;
        try {
            return MutualInterestState.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return MutualInterestState.NO_INTEREST;
        }
    }
}
