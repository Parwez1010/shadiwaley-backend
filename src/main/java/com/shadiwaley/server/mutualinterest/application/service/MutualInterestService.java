package com.shadiwaley.server.mutualinterest.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.dto.FamilyConsentAuthorizationResponse;
import com.shadiwaley.server.consent.dto.WithdrawConsentRequest;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.recommendation.application.service.RecommendationPermissionValidator;
import com.shadiwaley.server.crm.recommendation.application.service.RecommendationPrivacyConsentService;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.crm.recommendation.infrastructure.repository.CrmMatchRecommendationRepository;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestEvaluator;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.mutualinterest.dto.CustomerMutualInterestResponse;
import com.shadiwaley.server.mutualinterest.dto.MutualInterestPairResponse;
import com.shadiwaley.server.mutualinterest.dto.RecordCrmMutualDecisionRequest;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.mutualinterest.infrastructure.repository.MatchInterestPairRepository;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import com.shadiwaley.server.security.AuthUser;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MutualInterestService {

    private final MatchInterestPairRepository pairRepository;
    private final MatchInterestPairPersistenceHelper pairPersistenceHelper;
    private final UserProfileRepository userProfileRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final CrmCaseRepository crmCaseRepository;
    private final CrmMatchRecommendationRepository recommendationRepository;
    private final ProposalRepository proposalRepository;
    private final RishtaRequestRepository rishtaRequestRepository;
    private final FamilyConsentService familyConsentService;
    private final UserSafetyService userSafetyService;
    private final RecommendationPrivacyConsentService privacyConsentService;
    private final RecommendationPermissionValidator permissionValidator;
    private final AuditLogService auditLogService;

    @Transactional
    public MatchInterestPair getOrCreateAndEvaluate(UUID firstProfileId, UUID secondProfileId) {
        CanonicalPairKey key = CanonicalPairKey.of(firstProfileId, secondProfileId);
        if (pairRepository.findByPairKey(key.pairKey()).isEmpty()) {
            try {
                pairPersistenceHelper.insertPairIfAbsentInNewTx(firstProfileId, secondProfileId);
            } catch (DataIntegrityViolationException ignored) {
                // Concurrent thread committed the same canonical pairKey cleanly
            }
        }
        MatchInterestPair pair = pairRepository.findByPairKeyWithDetails(key.pairKey())
                .orElseThrow(() -> new EntityNotFoundException("Match pair not found"));
        reevaluatePair(pair);
        return pairRepository.saveAndFlush(pair);
    }

    @Transactional(readOnly = true)
    public MutualInterestPairResponse getAdminPairView(UUID firstProfileId, UUID secondProfileId) {
        UserProfile first = userProfileRepository.findById(firstProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found: " + firstProfileId));
        UserProfile second = userProfileRepository.findById(secondProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found: " + secondProfileId));

        assertAdminOrAssignedAgentReadAccess(first, second, null);
        CanonicalPairKey key = CanonicalPairKey.of(firstProfileId, secondProfileId);

        MatchInterestPair pair = pairRepository.findByPairKeyWithDetails(key.pairKey()).orElse(null);
        if (pair == null) {
            return buildEphemeralAdminResponse(key, first, second);
        }
        return toAdminResponse(pair);
    }

    @Transactional(readOnly = true)
    public Page<MutualInterestPairResponse> listAdminPairsForCustomer(
            UUID customerProfileId,
            MutualInterestState stateFilter,
            int page,
            int size
    ) {
        UserProfile customer = userProfileRepository.findById(customerProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Customer profile not found: " + customerProfileId));
        permissionValidator.assertCanAccessCustomerAndCase(customer, null);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        return pairRepository.findByProfileInvolvement(customerProfileId, stateFilter, PageRequest.of(safePage, safeSize))
                .map(this::toAdminResponse);
    }

    @Transactional
    public MutualInterestPairResponse recordCrmDecision(RecordCrmMutualDecisionRequest request) {
        if (request == null || request.getAuthorizingProfileId() == null || request.getCandidateProfileId() == null) {
            throw new IllegalArgumentException("authorizingProfileId and candidateProfileId are required");
        }
        if (request.getDecision() == null) {
            throw new IllegalArgumentException("decision is required");
        }

        UserProfile authorizing = userProfileRepository.findById(request.getAuthorizingProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Authorizing profile not found"));
        UserProfile candidate = userProfileRepository.findById(request.getCandidateProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Candidate profile not found"));

        CrmCase crmCase = request.getCrmCaseId() != null
                ? crmCaseRepository.findById(request.getCrmCaseId())
                        .orElseThrow(() -> new EntityNotFoundException("CRM case not found"))
                : null;
        if (crmCase != null
                && crmCase.getUserProfile() != null
                && crmCase.getUserProfile().getId().equals(candidate.getId())
                && !crmCase.getUserProfile().getId().equals(authorizing.getId())) {
            permissionValidator.assertCanAccessCustomerAndCase(candidate, crmCase);
            permissionValidator.assertCanAccessCustomerAndCase(authorizing, null);
        } else {
            permissionValidator.assertCanAccessCustomerAndCase(authorizing, crmCase);
        }

        if (isBlocked(authorizing, candidate)) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_BLOCKED",
                    "Cannot record mutual-interest action: relationship is restricted by a user safety block"
            );
        }

        EmployeeAccount actor = permissionValidator.getCurrentEmployeeOrNull();
        if (actor == null) {
            throw new LifecycleConflictException("EMPLOYEE_CONTEXT_REQUIRED", "Authenticated CRM employee is required");
        }

        MatchInterestPair pair = getOrCreateAndEvaluate(authorizing.getId(), candidate.getId());
        CrmMatchRecommendation rec = resolveDirectionalRecommendation(authorizing.getId(), candidate.getId(), request.getRecommendationId());

        Instant now = Instant.now();
        boolean isSideA = CanonicalPairKey.of(authorizing.getId(), candidate.getId()).isSideA(authorizing.getId());

        if (request.getDecision() == SideInterestDecision.WITHDRAWN) {
            String reason = request.getReason() != null && !request.getReason().isBlank()
                    ? request.getReason().trim()
                    : "Interest and consent withdrawn via CRM";
            familyConsentService.withdrawConsent(
                    authorizing,
                    candidate,
                    null,
                    reason,
                    LifecycleActorType.EMPLOYEE,
                    null,
                    actor
            );
            applySideUpdate(pair, isSideA, SideInterestDecision.WITHDRAWN, now, LifecycleActorType.EMPLOYEE, null, rec);
        } else if (request.getDecision() == SideInterestDecision.INTERESTED) {
            // Re-validate opposite side, account status, and profile status
            privacyConsentService.validateCandidateEligibility(authorizing, candidate);

            FamilyConsentAuthorization auth = familyConsentService.recordCrmAssistedAuthorization(
                    authorizing,
                    candidate,
                    actor,
                    request.isWaliAuthorizationConfirmed(),
                    request.getGuardianName(),
                    request.getGuardianRelation(),
                    request.getAuthorizationSource(),
                    request.getEvidenceReference(),
                    request.getConsentScope(),
                    AuthorizedActionType.EXPRESS_INTEREST,
                    request.getAuthorizedAt(),
                    request.getIdempotencyKey(),
                    rec,
                    pair.getFormalProposal()
            );
            auth.setMatchInterestPairId(pair.getId());
            applySideUpdate(pair, isSideA, SideInterestDecision.INTERESTED, now, LifecycleActorType.EMPLOYEE, auth, rec);
        } else {
            applySideUpdate(pair, isSideA, request.getDecision(), now, LifecycleActorType.EMPLOYEE, null, rec);
        }

        if (rec != null) {
            syncRecommendationStatusFromMutualDecision(rec, request.getDecision(), request.getReason(), now);
        }

        reevaluatePair(pair);
        MatchInterestPair saved = pairRepository.saveAndFlush(pair);

        auditLogService.record(
                AuditAction.SYSTEM_ACTION,
                AuditEntityType.PROPOSAL,
                saved.getId(),
                "CRM recorded mutual-interest decision " + request.getDecision() + " for " + authorizing.getDisplayId(),
                "pairBusinessId=" + saved.getBusinessId()
                        + ",mutualState=" + saved.getMutualState().name()
                        + (request.getAuthorizationSource() != null ? ",source=" + request.getAuthorizationSource().trim() : "")
                        + (request.getEvidenceReference() != null ? ",evidenceRef=" + request.getEvidenceReference().trim() : "")
                        + (request.getAuthorizedAt() != null ? ",authorizedAt=" + request.getAuthorizedAt() : "")
        );
        return toAdminResponse(saved);
    }

    @Transactional
    public MutualInterestPairResponse withdrawConsentViaCrm(WithdrawConsentRequest request) {
        if (request == null || request.getAuthorizingProfileId() == null) {
            throw new IllegalArgumentException("authorizingProfileId is required");
        }
        UserProfile authorizing = userProfileRepository.findById(request.getAuthorizingProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Authorizing profile not found"));
        UserProfile counterparty = request.getCounterpartyProfileId() != null
                ? userProfileRepository.findById(request.getCounterpartyProfileId())
                        .orElseThrow(() -> new EntityNotFoundException("Counterparty profile not found"))
                : null;

        permissionValidator.assertCanAccessCustomerAndCase(authorizing, null);
        EmployeeAccount actor = permissionValidator.getCurrentEmployeeOrNull();
        if (actor == null) {
            throw new LifecycleConflictException("EMPLOYEE_CONTEXT_REQUIRED", "Authenticated CRM employee is required");
        }

        familyConsentService.withdrawConsent(
                authorizing,
                counterparty,
                request.getAuthorizationId(),
                request.getReason(),
                LifecycleActorType.EMPLOYEE,
                null,
                actor
        );

        if (counterparty != null) {
            MatchInterestPair pair = getOrCreateAndEvaluate(authorizing.getId(), counterparty.getId());
            boolean isSideA = CanonicalPairKey.of(authorizing.getId(), counterparty.getId()).isSideA(authorizing.getId());
            applySideUpdate(pair, isSideA, SideInterestDecision.WITHDRAWN, Instant.now(), LifecycleActorType.EMPLOYEE, null, null);
            reevaluatePair(pair);
            return toAdminResponse(pairRepository.saveAndFlush(pair));
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Customer Self-Service APIs (Strictly derived from AuthUser)
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public CustomerMutualInterestResponse getCustomerPairSummary(UUID targetProfileId) {
        UUID currentUserId = AuthUser.getCurrentUserId();
        UserProfile myProfile = userProfileRepository.findByUserAccountId(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated customer profile not found"));
        UserProfile targetProfile = userProfileRepository.findById(targetProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Target profile not found"));

        if (Objects.equals(myProfile.getId(), targetProfile.getId())) {
            throw new IllegalArgumentException("Cannot evaluate mutual interest with your own profile");
        }

        CanonicalPairKey key = CanonicalPairKey.of(myProfile.getId(), targetProfile.getId());
        MatchInterestPair pair = pairRepository.findByPairKeyWithDetails(key.pairKey()).orElse(null);

        boolean blocked = isBlocked(myProfile, targetProfile);
        ParentProfile myParent = parentProfileRepository.findByUserAccountId(currentUserId).orElse(null);
        boolean myParentComplete = familyConsentService.isParentProfileComplete(myParent);
        Optional<FamilyConsentAuthorization> myAuth = familyConsentService
                .findLatestActiveAuthorizationForPair(myProfile.getId(), targetProfile.getId());
        boolean myAuthActive = familyConsentService.hasActiveAuthorizationForPair(myProfile, targetProfile.getId());
        boolean withdrawnBetween = familyConsentService.isConsentWithdrawnBetween(myProfile.getId(), targetProfile.getId())
                || familyConsentService.isConsentWithdrawnForProfile(myProfile);

        if (pair == null) {
            return CustomerMutualInterestResponse.builder()
                    .myProfileId(myProfile.getId())
                    .otherProfileId(targetProfile.getId())
                    .otherProfileDisplayId(targetProfile.getDisplayId())
                    .otherCandidateFirstName(targetProfile.getCandidateFirstName())
                    .myDecision(SideInterestDecision.NO_RESPONSE)
                    .myParentProfileComplete(myParentComplete)
                    .myAuthorizationActive(myAuthActive)
                    .myAuthorizationStatus(myAuth.map(FamilyConsentAuthorization::getStatus).orElse(null))
                    .myVerificationMode(myAuth.map(FamilyConsentAuthorization::getVerificationMode).orElse(null))
                    .otherSideDecision(SideInterestDecision.NO_RESPONSE)
                    .otherSideAuthorizationPending(false)
                    .mutualState(blocked ? MutualInterestState.BLOCKED_OR_INELIGIBLE : MutualInterestState.NO_INTEREST)
                    .mutualStateLabel(toCustomerLabel(blocked ? MutualInterestState.BLOCKED_OR_INELIGIBLE : MutualInterestState.NO_INTEREST))
                    .customerStatusSummary(blocked
                            ? "Relationship restricted due to safety block"
                            : "Express interest with Family / Wali confirmation when ready")
                    .canExpressInterest(!blocked && myParentComplete)
                    .canWithdrawInterest(false)
                    .canSendFormalRequest(!blocked && myParentComplete)
                    .consentWithdrawn(withdrawnBetween)
                    .blocked(blocked)
                    .blockReason(blocked ? "Safety block active" : (!myParentComplete ? "Complete Parent / Wali details first" : null))
                    .build();
        }

        boolean amSideA = key.isSideA(myProfile.getId());
        SideInterestDecision myDecision = amSideA ? pair.getSideADecision() : pair.getSideBDecision();
        Instant myDecidedAt = amSideA ? pair.getSideADecidedAt() : pair.getSideBDecidedAt();
        SideInterestDecision otherDecision = amSideA ? pair.getSideBDecision() : pair.getSideADecision();
        boolean otherAuthActive = familyConsentService.hasActiveAuthorizationForPair(targetProfile, myProfile.getId());

        Proposal formalProposal = pair.getFormalProposal();
        RishtaRequest formalRishta = pair.getFormalRishtaRequest();
        boolean hasActiveFormal = (formalProposal != null && ProposalTransitionPolicy.ACTIVE_STATUSES.contains(formalProposal.getStatus()))
                || (formalRishta != null && (formalRishta.getStatus() == RishtaRequestStatus.PENDING || formalRishta.getStatus() == RishtaRequestStatus.ACCEPTED));

        MutualInterestEvaluator.EvaluationResult eval = evaluateInput(pair);

        return CustomerMutualInterestResponse.builder()
                .pairId(pair.getId())
                .pairBusinessId(pair.getBusinessId())
                .myProfileId(myProfile.getId())
                .otherProfileId(targetProfile.getId())
                .otherProfileDisplayId(targetProfile.getDisplayId())
                .otherCandidateFirstName(targetProfile.getCandidateFirstName())
                .myDecision(myDecision)
                .myDecidedAt(myDecidedAt)
                .myParentProfileComplete(myParentComplete)
                .myAuthorizationActive(myAuthActive)
                .myAuthorizationStatus(myAuth.map(FamilyConsentAuthorization::getStatus).orElse(null))
                .myVerificationMode(myAuth.map(FamilyConsentAuthorization::getVerificationMode).orElse(null))
                .otherSideDecision(otherDecision)
                .otherSideAuthorizationPending(otherDecision == SideInterestDecision.INTERESTED && !otherAuthActive)
                .mutualState(eval.state())
                .mutualStateLabel(toCustomerLabel(eval.state()))
                .customerStatusSummary(toCustomerSummary(eval.state(), myDecision, otherDecision))
                .formalProposalId(formalProposal != null ? formalProposal.getId() : null)
                .formalProposalBusinessId(formalProposal != null ? formalProposal.getBusinessId() : null)
                .formalProposalStatus(formalProposal != null ? formalProposal.getStatus() : null)
                .formalRishtaRequestId(formalRishta != null ? formalRishta.getId() : null)
                .formalRishtaRequestBusinessId(formalRishta != null ? formalRishta.getBusinessId() : null)
                .canExpressInterest(!blocked && !withdrawnBetween && myParentComplete && !hasActiveFormal
                        && (myDecision != SideInterestDecision.INTERESTED
                        || eval.state() == MutualInterestState.AUTHORIZATION_PENDING && !myAuthActive))
                .canWithdrawInterest(!blocked && (myDecision == SideInterestDecision.INTERESTED || myAuthActive))
                .canSendFormalRequest(!blocked && myParentComplete && !hasActiveFormal && eval.state() != MutualInterestState.ONE_SIDE_REJECTED)
                .consentWithdrawn(withdrawnBetween || eval.state() == MutualInterestState.INTEREST_WITHDRAWN)
                .blocked(blocked)
                .blockReason(blocked ? "Safety block active" : (!myParentComplete ? "Complete Parent / Wali details first" : null))
                .build();
    }

    @Transactional
    public CustomerMutualInterestResponse expressCustomerInterest(
            UUID targetProfileId,
            boolean guardianConfirmed,
            String guardianName,
            com.shadiwaley.server.parent.domain.ParentRelation guardianRelation,
            String consentScope,
            String idempotencyKey
    ) {
        UUID currentUserId = AuthUser.getCurrentUserId();
        UserProfile myProfile = userProfileRepository.findByUserAccountId(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated customer profile not found"));
        UserProfile targetProfile = userProfileRepository.findById(targetProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Target profile not found"));

        if (isBlocked(myProfile, targetProfile)) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_BLOCKED",
                    "Cannot express interest due to safety block between families"
            );
        }

        privacyConsentService.validateCandidateEligibility(myProfile, targetProfile);

        FamilyConsentAuthorization auth = familyConsentService.recordCustomerOrGuardianAuthorization(
                myProfile,
                targetProfile,
                currentUserId,
                guardianConfirmed,
                guardianName,
                guardianRelation,
                AuthorizedActionType.EXPRESS_INTEREST,
                consentScope != null ? consentScope : "MUTUAL_INTEREST",
                idempotencyKey,
                null,
                null,
                null
        );

        MatchInterestPair pair = getOrCreateAndEvaluate(myProfile.getId(), targetProfile.getId());
        auth.setMatchInterestPairId(pair.getId());

        boolean amSideA = CanonicalPairKey.of(myProfile.getId(), targetProfile.getId()).isSideA(myProfile.getId());
        LifecycleActorType actorType = guardianConfirmed ? LifecycleActorType.GUARDIAN : LifecycleActorType.CUSTOMER;
        applySideUpdate(pair, amSideA, SideInterestDecision.INTERESTED, Instant.now(), actorType, auth, null);

        reevaluatePair(pair);
        pairRepository.saveAndFlush(pair);
        return getCustomerPairSummary(targetProfileId);
    }

    @Transactional
    public CustomerMutualInterestResponse withdrawCustomerInterestOrConsent(
            UUID targetProfileId,
            String reason
    ) {
        UUID currentUserId = AuthUser.getCurrentUserId();
        UserProfile myProfile = userProfileRepository.findByUserAccountId(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated customer profile not found"));
        UserProfile targetProfile = userProfileRepository.findById(targetProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Target profile not found"));

        familyConsentService.withdrawConsent(
                myProfile,
                targetProfile,
                null,
                reason != null && !reason.isBlank() ? reason.trim() : "Withdrawn by customer family",
                LifecycleActorType.CUSTOMER,
                myProfile.getUserAccount(),
                null
        );

        MatchInterestPair pair = getOrCreateAndEvaluate(myProfile.getId(), targetProfile.getId());
        boolean amSideA = CanonicalPairKey.of(myProfile.getId(), targetProfile.getId()).isSideA(myProfile.getId());
        applySideUpdate(pair, amSideA, SideInterestDecision.WITHDRAWN, Instant.now(), LifecycleActorType.CUSTOMER, null, null);
        reevaluatePair(pair);
        pairRepository.saveAndFlush(pair);
        return getCustomerPairSummary(targetProfileId);
    }

    // -------------------------------------------------------------------------
    // Cross-module synchronization hooks (Recommendation / RishtaRequest / Proposal)
    // -------------------------------------------------------------------------

    @Transactional
    public void syncFromRecommendationFeedback(CrmMatchRecommendation rec, SideInterestDecision decision) {
        if (rec == null || rec.getCustomerProfile() == null || rec.getCandidateProfile() == null) {
            return;
        }
        MatchInterestPair pair = getOrCreateAndEvaluate(rec.getCustomerProfile().getId(), rec.getCandidateProfile().getId());
        boolean customerIsSideA = CanonicalPairKey.of(rec.getCustomerProfile().getId(), rec.getCandidateProfile().getId())
                .isSideA(rec.getCustomerProfile().getId());
        if (customerIsSideA) {
            pair.setRecAToB(rec);
        } else {
            pair.setRecBToA(rec);
        }
        if (decision != null) {
            FamilyConsentAuthorization activeAuth = familyConsentService
                    .findLatestActiveAuthorizationForPair(rec.getCustomerProfile().getId(), rec.getCandidateProfile().getId())
                    .orElse(null);
            applySideUpdate(pair, customerIsSideA, decision, Instant.now(), LifecycleActorType.EMPLOYEE, activeAuth, rec);
        }
        if (rec.getFormalProposal() != null && pair.getFormalProposal() == null) {
            pair.setFormalProposal(rec.getFormalProposal());
        }
        if (rec.getFormalRishtaRequest() != null && pair.getFormalRishtaRequest() == null) {
            pair.setFormalRishtaRequest(rec.getFormalRishtaRequest());
        }
        reevaluatePair(pair);
        pairRepository.saveAndFlush(pair);
    }

    @Transactional
    public void syncFromRishtaRequest(
            RishtaRequest rishta,
            SideInterestDecision senderDecision,
            SideInterestDecision receiverDecision,
            FamilyConsentAuthorization auth,
            UUID actingProfileId,
            LifecycleActorType actorType
    ) {
        if (rishta == null || rishta.getSenderProfile() == null || rishta.getReceiverProfile() == null) {
            return;
        }
        MatchInterestPair pair = getOrCreateAndEvaluate(rishta.getSenderProfile().getId(), rishta.getReceiverProfile().getId());
        pair.setFormalRishtaRequest(rishta);
        if (pair.getFormalProposal() == null) {
            proposalRepository.findByRishtaRequestId(rishta.getId()).ifPresent(pair::setFormalProposal);
        }
        CanonicalPairKey key = CanonicalPairKey.of(rishta.getSenderProfile().getId(), rishta.getReceiverProfile().getId());
        Instant now = Instant.now();

        if (senderDecision != null) {
            boolean senderIsA = key.isSideA(rishta.getSenderProfile().getId());
            FamilyConsentAuthorization senderAuth = Objects.equals(actingProfileId, rishta.getSenderProfile().getId())
                    ? auth
                    : familyConsentService.findLatestActiveAuthorizationForPair(
                            rishta.getSenderProfile().getId(), rishta.getReceiverProfile().getId()).orElse(null);
            applySideUpdate(pair, senderIsA, senderDecision, now, actorType, senderAuth, null);
        }
        if (receiverDecision != null) {
            boolean receiverIsA = key.isSideA(rishta.getReceiverProfile().getId());
            FamilyConsentAuthorization receiverAuth = Objects.equals(actingProfileId, rishta.getReceiverProfile().getId())
                    ? auth
                    : familyConsentService.findLatestActiveAuthorizationForPair(
                            rishta.getReceiverProfile().getId(), rishta.getSenderProfile().getId()).orElse(null);
            applySideUpdate(pair, receiverIsA, receiverDecision, now, actorType, receiverAuth, null);
        }
        reevaluatePair(pair);
        pairRepository.saveAndFlush(pair);
    }

    @Transactional
    public void syncFromProposal(Proposal proposal, FamilyConsentAuthorization auth, UUID actingProfileId, LifecycleActorType actorType) {
        if (proposal == null || proposal.getFromProfile() == null || proposal.getToProfile() == null) {
            return;
        }
        MatchInterestPair pair = getOrCreateAndEvaluate(proposal.getFromProfile().getId(), proposal.getToProfile().getId());
        pair.setFormalProposal(proposal);
        if (proposal.getRishtaRequest() != null) {
            pair.setFormalRishtaRequest(proposal.getRishtaRequest());
        }

        CanonicalPairKey key = CanonicalPairKey.of(proposal.getFromProfile().getId(), proposal.getToProfile().getId());
        boolean fromIsA = key.isSideA(proposal.getFromProfile().getId());
        Instant now = Instant.now();

        switch (proposal.getStatus()) {
            case SENT, VIEWED, INTERESTED, SHORTLISTED, MEETING_DISCUSSION -> {
                FamilyConsentAuthorization fromAuth = Objects.equals(actingProfileId, proposal.getFromProfile().getId())
                        ? auth
                        : familyConsentService.findLatestActiveAuthorizationForPair(
                                proposal.getFromProfile().getId(), proposal.getToProfile().getId()).orElse(null);
                applySideUpdate(pair, fromIsA, SideInterestDecision.INTERESTED, now, actorType, fromAuth, null);
                if (proposal.getStatus() == ProposalStatus.INTERESTED || proposal.getStatus() == ProposalStatus.MEETING_DISCUSSION) {
                    applySideUpdate(pair, !fromIsA, SideInterestDecision.INTERESTED, now, actorType,
                            familyConsentService.findLatestActiveAuthorizationForPair(
                                    proposal.getToProfile().getId(), proposal.getFromProfile().getId()).orElse(null), null);
                }
            }
            case ACCEPTED -> {
                applySideUpdate(pair, fromIsA, SideInterestDecision.INTERESTED, now, actorType,
                        familyConsentService.findLatestActiveAuthorizationForPair(
                                proposal.getFromProfile().getId(), proposal.getToProfile().getId()).orElse(null), null);
                FamilyConsentAuthorization toAuth = Objects.equals(actingProfileId, proposal.getToProfile().getId())
                        ? auth
                        : familyConsentService.findLatestActiveAuthorizationForPair(
                                proposal.getToProfile().getId(), proposal.getFromProfile().getId()).orElse(null);
                applySideUpdate(pair, !fromIsA, SideInterestDecision.INTERESTED, now, actorType, toAuth, null);
            }
            case REJECTED, NOT_INTERESTED -> {
                boolean actingIsA = actingProfileId != null ? key.isSideA(actingProfileId) : !fromIsA;
                applySideUpdate(pair, actingIsA, SideInterestDecision.REJECTED, now, actorType, null, null);
            }
            case CANCELLED -> {
                boolean actingIsA = actingProfileId != null ? key.isSideA(actingProfileId) : fromIsA;
                applySideUpdate(pair, actingIsA, SideInterestDecision.WITHDRAWN, now, actorType, null, null);
            }
            case EXPIRED -> {
                // Keep prior interest state intact while re-evaluating formal lock
            }
        }
        linkFormalProposalToRecommendations(pair, proposal);
        reevaluatePair(pair);
        pairRepository.saveAndFlush(pair);
    }

    @Transactional(readOnly = true)
    public Map<String, MatchInterestPair> findPairsByKeys(Collection<String> pairKeys) {
        if (pairKeys == null || pairKeys.isEmpty()) {
            return Map.of();
        }
        Map<String, MatchInterestPair> map = new HashMap<>();
        for (MatchInterestPair p : pairRepository.findByPairKeyIn(pairKeys)) {
            map.put(p.getPairKey(), p);
        }
        return map;
    }

    // -------------------------------------------------------------------------
    // Evaluation & mapping helpers
    // -------------------------------------------------------------------------

    private void reevaluatePair(MatchInterestPair pair) {
        MutualInterestEvaluator.EvaluationResult result = evaluateInput(pair);
        pair.setMutualState(result.state());
        pair.setLastStateReason(result.reason());
        pair.setLastEvaluatedAt(Instant.now());
    }

    private MutualInterestEvaluator.EvaluationResult evaluateInput(MatchInterestPair pair) {
        UserProfile profileA = pair.getProfileA();
        UserProfile profileB = pair.getProfileB();

        boolean blocked = isBlocked(profileA, profileB);
        String ineligibilityReason = resolveIneligibilityReason(profileA, profileB);
        boolean eligible = ineligibilityReason == null;

        boolean aWithdrawn = familyConsentService.isConsentWithdrawnForProfile(profileA)
                || isPairConsentWithdrawn(profileA.getId(), pair.getPairKey());
        boolean bWithdrawn = familyConsentService.isConsentWithdrawnForProfile(profileB)
                || isPairConsentWithdrawn(profileB.getId(), pair.getPairKey());

        boolean aAuthorized = familyConsentService.hasActiveAuthorizationForPair(profileA, profileB.getId());
        boolean bAuthorized = familyConsentService.hasActiveAuthorizationForPair(profileB, profileA.getId());

        Proposal fp = pair.getFormalProposal();
        RishtaRequest fr = pair.getFormalRishtaRequest();
        boolean formalActive = (fp != null && ProposalTransitionPolicy.ACTIVE_STATUSES.contains(fp.getStatus()))
                || (fr != null && (fr.getStatus() == RishtaRequestStatus.PENDING || fr.getStatus() == RishtaRequestStatus.ACCEPTED));

        return MutualInterestEvaluator.evaluate(new MutualInterestEvaluator.EvaluationInput(
                pair.getSideADecision(),
                aAuthorized,
                aWithdrawn,
                pair.getSideBDecision(),
                bAuthorized,
                bWithdrawn,
                blocked,
                eligible,
                formalActive,
                ineligibilityReason
        ));
    }

    private boolean isPairConsentWithdrawn(UUID authorizingProfileId, String pairKey) {
        if (authorizingProfileId == null || pairKey == null) {
            return false;
        }
        // Derive counterparty check cleanly via ConsentService
        String[] parts = pairKey.split(":");
        if (parts.length != 2) return false;
        UUID other = parts[0].equals(authorizingProfileId.toString()) ? UUID.fromString(parts[1]) : UUID.fromString(parts[0]);
        return familyConsentService.isConsentWithdrawnBetween(authorizingProfileId, other)
                && !familyConsentService.findLatestActiveAuthorizationForPair(authorizingProfileId, other).isPresent();
    }

    private boolean isBlocked(UserProfile a, UserProfile b) {
        if (a == null || b == null || a.getUserAccount() == null || b.getUserAccount() == null) {
            return false;
        }
        return userSafetyService.isBlockedBetween(a.getUserAccount().getId(), b.getUserAccount().getId());
    }

    private String resolveIneligibilityReason(UserProfile a, UserProfile b) {
        if (a == null || b == null || a.getUserAccount() == null || b.getUserAccount() == null) {
            return "One or both user accounts are missing";
        }
        if (a.getUserAccount().getAccountStatus() != null && !"ACTIVE".equalsIgnoreCase(a.getUserAccount().getAccountStatus())) {
            return "Account " + a.getDisplayId() + " is not ACTIVE";
        }
        if (b.getUserAccount().getAccountStatus() != null && !"ACTIVE".equalsIgnoreCase(b.getUserAccount().getAccountStatus())) {
            return "Account " + b.getDisplayId() + " is not ACTIVE";
        }
        if (a.getUserAccount().getSide() == b.getUserAccount().getSide()) {
            return "Profiles are on the same matrimonial side";
        }
        if (a.getProfileStatus() != ProfileStatus.LIVE && a.getProfileStatus() != ProfileStatus.VERIFIED) {
            return "Profile " + a.getDisplayId() + " is not LIVE/VERIFIED (" + a.getProfileStatus() + ")";
        }
        if (b.getProfileStatus() != ProfileStatus.LIVE && b.getProfileStatus() != ProfileStatus.VERIFIED) {
            return "Profile " + b.getDisplayId() + " is not LIVE/VERIFIED (" + b.getProfileStatus() + ")";
        }
        return null;
    }

    private void applySideUpdate(
            MatchInterestPair pair,
            boolean isSideA,
            SideInterestDecision decision,
            Instant decidedAt,
            LifecycleActorType actorType,
            FamilyConsentAuthorization auth,
            CrmMatchRecommendation rec
    ) {
        if (isSideA) {
            pair.setSideADecision(decision);
            pair.setSideADecidedAt(decidedAt);
            pair.setSideAActorType(actorType);
            if (auth != null) {
                pair.setSideAAuthorization(auth);
            } else if (decision == SideInterestDecision.WITHDRAWN || decision == SideInterestDecision.REJECTED) {
                pair.setSideAAuthorization(null);
            }
            if (rec != null) {
                pair.setRecAToB(Objects.equals(rec.getCustomerProfile().getId(), pair.getProfileA().getId()) ? rec : pair.getRecAToB());
                pair.setRecBToA(Objects.equals(rec.getCustomerProfile().getId(), pair.getProfileB().getId()) ? rec : pair.getRecBToA());
            }
        } else {
            pair.setSideBDecision(decision);
            pair.setSideBDecidedAt(decidedAt);
            pair.setSideBActorType(actorType);
            if (auth != null) {
                pair.setSideBAuthorization(auth);
            } else if (decision == SideInterestDecision.WITHDRAWN || decision == SideInterestDecision.REJECTED) {
                pair.setSideBAuthorization(null);
            }
            if (rec != null) {
                pair.setRecAToB(Objects.equals(rec.getCustomerProfile().getId(), pair.getProfileA().getId()) ? rec : pair.getRecAToB());
                pair.setRecBToA(Objects.equals(rec.getCustomerProfile().getId(), pair.getProfileB().getId()) ? rec : pair.getRecBToA());
            }
        }
    }

    private CrmMatchRecommendation resolveDirectionalRecommendation(UUID customerId, UUID candidateId, UUID explicitRecId) {
        if (explicitRecId != null) {
            CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(explicitRecId)
                    .orElseThrow(() -> new EntityNotFoundException("Recommendation not found: " + explicitRecId));
            if (!Objects.equals(rec.getCustomerProfile().getId(), customerId)
                    || !Objects.equals(rec.getCandidateProfile().getId(), candidateId)) {
                throw new IllegalArgumentException("Recommendation does not match (authorizingProfileId, candidateProfileId)");
            }
            return rec;
        }
        return recommendationRepository.findByCustomerProfileIdAndCandidateProfileId(customerId, candidateId).orElse(null);
    }

    private void syncRecommendationStatusFromMutualDecision(
            CrmMatchRecommendation rec,
            SideInterestDecision decision,
            String reason,
            Instant now
    ) {
        if (rec.getFormalProposal() != null || rec.getFormalRishtaRequest() != null) {
            return;
        }
        RecommendationStatus mapped = switch (decision) {
            case INTERESTED -> RecommendationStatus.INTERESTED;
            case REJECTED, WITHDRAWN -> RecommendationStatus.NOT_INTERESTED;
            case MAYBE -> RecommendationStatus.MAYBE;
            case NEED_MORE_INFO -> RecommendationStatus.NEED_MORE_INFO;
            case NO_RESPONSE -> rec.getCurrentStatus();
        };
        if (mapped != rec.getCurrentStatus()) {
            rec.setCurrentStatus(mapped);
            rec.setLastFeedbackAt(now);
            rec.setLatestActivityAt(now);
            if (mapped == RecommendationStatus.NOT_INTERESTED && reason != null && !reason.isBlank()) {
                rec.setLastRejectionNotes(reason.trim());
            }
            recommendationRepository.save(rec);
        }
    }

    private void linkFormalProposalToRecommendations(MatchInterestPair pair, Proposal proposal) {
        if (pair.getRecAToB() != null && pair.getRecAToB().getFormalProposal() == null) {
            pair.getRecAToB().setFormalProposal(proposal);
            recommendationRepository.save(pair.getRecAToB());
        }
        if (pair.getRecBToA() != null && pair.getRecBToA().getFormalProposal() == null) {
            pair.getRecBToA().setFormalProposal(proposal);
            recommendationRepository.save(pair.getRecBToA());
        }
    }

    private void assertAdminOrAssignedAgentAccess(UserProfile first, UserProfile second, CrmCase explicitCase) {
        try {
            permissionValidator.assertCanAccessCustomerAndCase(first, explicitCase);
        } catch (org.springframework.security.access.AccessDeniedException ex) {
            permissionValidator.assertCanAccessCustomerAndCase(second, explicitCase);
        }
    }

    private void assertAdminOrAssignedAgentReadAccess(UserProfile first, UserProfile second, CrmCase explicitCase) {
        try {
            permissionValidator.assertCanViewCustomerAndCase(first, explicitCase);
        } catch (org.springframework.security.access.AccessDeniedException ex) {
            permissionValidator.assertCanViewCustomerAndCase(second, explicitCase);
        }
    }

    private MutualInterestPairResponse buildEphemeralAdminResponse(CanonicalPairKey key, UserProfile first, UserProfile second) {
        UserProfile profileA = key.isSideA(first.getId()) ? first : second;
        UserProfile profileB = key.isSideA(first.getId()) ? second : first;
        MatchInterestPair temp = new MatchInterestPair();
        temp.setPairKey(key.pairKey());
        temp.setProfileA(profileA);
        temp.setProfileB(profileB);
        temp.setSideADecision(SideInterestDecision.NO_RESPONSE);
        temp.setSideBDecision(SideInterestDecision.NO_RESPONSE);
        reevaluatePair(temp);
        return toAdminResponse(temp);
    }

    public MutualInterestPairResponse toAdminResponse(MatchInterestPair pair) {
        UserProfile profileA = pair.getProfileA();
        UserProfile profileB = pair.getProfileB();

        ParentProfile parentA = profileA.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(profileA.getUserAccount().getId()).orElse(null)
                : null;
        ParentProfile parentB = profileB.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(profileB.getUserAccount().getId()).orElse(null)
                : null;

        boolean aComplete = familyConsentService.isParentProfileComplete(parentA);
        boolean bComplete = familyConsentService.isParentProfileComplete(parentB);

        Optional<FamilyConsentAuthorization> authA = Optional.ofNullable(pair.getSideAAuthorization())
                .or(() -> familyConsentService.findLatestActiveAuthorizationForPair(profileA.getId(), profileB.getId()));
        Optional<FamilyConsentAuthorization> authB = Optional.ofNullable(pair.getSideBAuthorization())
                .or(() -> familyConsentService.findLatestActiveAuthorizationForPair(profileB.getId(), profileA.getId()));

        boolean aAuthorized = familyConsentService.hasActiveAuthorizationForPair(profileA, profileB.getId());
        boolean bAuthorized = familyConsentService.hasActiveAuthorizationForPair(profileB, profileA.getId());

        List<String> missingAuths = new ArrayList<>();
        if (!aAuthorized) missingAuths.add(profileA.getDisplayId() + " (" + profileA.getCandidateFirstName() + ")");
        if (!bAuthorized) missingAuths.add(profileB.getDisplayId() + " (" + profileB.getCandidateFirstName() + ")");

        MutualInterestEvaluator.EvaluationResult eval = evaluateInput(pair);

        Proposal fp = pair.getFormalProposal();
        RishtaRequest fr = pair.getFormalRishtaRequest();
        List<FamilyConsentAuthorizationResponse> ledger = familyConsentService.getLedgerForPair(profileA.getId(), profileB.getId());

        return MutualInterestPairResponse.builder()
                .pairId(pair.getId())
                .pairBusinessId(pair.getBusinessId())
                .pairKey(pair.getPairKey())
                .version(pair.getVersion())
                .profileAId(profileA.getId())
                .profileABusinessId(profileA.getDisplayId())
                .profileAName(profileA.getCandidateFirstName())
                .profileASide(profileA.getUserAccount() != null && profileA.getUserAccount().getSide() != null
                        ? profileA.getUserAccount().getSide().name() : null)
                .sideADecision(pair.getSideADecision())
                .sideADecidedAt(pair.getSideADecidedAt())
                .sideAActorType(pair.getSideAActorType())
                .sideAParentProfileComplete(aComplete)
                .sideAAuthorized(aAuthorized)
                .sideAAuthorizationStatus(authA.map(FamilyConsentAuthorization::getStatus).orElse(null))
                .sideAVerificationMode(authA.map(FamilyConsentAuthorization::getVerificationMode).orElse(null))
                .sideAGuardianName(parentA != null ? parentA.getParentName() : null)
                .profileBId(profileB.getId())
                .profileBBusinessId(profileB.getDisplayId())
                .profileBName(profileB.getCandidateFirstName())
                .profileBSide(profileB.getUserAccount() != null && profileB.getUserAccount().getSide() != null
                        ? profileB.getUserAccount().getSide().name() : null)
                .sideBDecision(pair.getSideBDecision())
                .sideBDecidedAt(pair.getSideBDecidedAt())
                .sideBActorType(pair.getSideBActorType())
                .sideBParentProfileComplete(bComplete)
                .sideBAuthorized(bAuthorized)
                .sideBAuthorizationStatus(authB.map(FamilyConsentAuthorization::getStatus).orElse(null))
                .sideBVerificationMode(authB.map(FamilyConsentAuthorization::getVerificationMode).orElse(null))
                .sideBGuardianName(parentB != null ? parentB.getParentName() : null)
                .mutualState(eval.state())
                .mutualStateLabel(toAdminLabel(eval.state()))
                .stateReason(eval.reason())
                .lastEvaluatedAt(pair.getLastEvaluatedAt())
                .recAToBId(pair.getRecAToB() != null ? pair.getRecAToB().getId() : null)
                .recAToBBusinessId(pair.getRecAToB() != null ? pair.getRecAToB().getBusinessId() : null)
                .recBToAId(pair.getRecBToA() != null ? pair.getRecBToA().getId() : null)
                .recBToABusinessId(pair.getRecBToA() != null ? pair.getRecBToA().getBusinessId() : null)
                .formalProposalId(fp != null ? fp.getId() : null)
                .formalProposalBusinessId(fp != null ? fp.getBusinessId() : null)
                .formalProposalStatus(fp != null ? fp.getStatus() : null)
                .formalRishtaRequestId(fr != null ? fr.getId() : null)
                .formalRishtaRequestBusinessId(fr != null ? fr.getBusinessId() : null)
                .formalRishtaRequestStatus(fr != null ? fr.getStatus() : null)
                .eligibleForFormalConversion(eval.state() == MutualInterestState.ELIGIBLE_FOR_FORMAL)
                .blocked(eval.state() == MutualInterestState.BLOCKED_OR_INELIGIBLE)
                .nextPermittedAction(determineNextPermittedAction(eval.state()))
                .blockReason(eval.state() == MutualInterestState.ELIGIBLE_FOR_FORMAL
                        || eval.state() == MutualInterestState.FORMAL_LINKED
                        ? null
                        : eval.reason())
                .missingAuthorizations(missingAuths)
                .consentLedger(ledger)
                .build();
    }

    private String determineNextPermittedAction(MutualInterestState state) {
        return switch (state) {
            case NO_INTEREST -> "RECORD_INITIAL_FAMILY_INTEREST";
            case FAMILY_A_INTERESTED -> "AWAIT_OR_RECORD_FAMILY_B_DECISION";
            case FAMILY_B_INTERESTED -> "AWAIT_OR_RECORD_FAMILY_A_DECISION";
            case BOTH_INTERESTED_VALIDATION_REQUIRED -> "VALIDATE_PROFILE_ELIGIBILITY";
            case AUTHORIZATION_PENDING -> "COMPLETE_MISSING_WALI_AUTHORIZATION";
            case ELIGIBLE_FOR_FORMAL -> "CONVERT_TO_FORMAL_PROPOSAL";
            case FORMAL_LINKED -> "MANAGE_IN_RISHTA_PIPELINE";
            case INTEREST_WITHDRAWN, ONE_SIDE_REJECTED, BLOCKED_OR_INELIGIBLE -> "BLOCKED_NO_PROGRESSION";
        };
    }

    public static String toAdminLabel(MutualInterestState state) {
        if (state == null) return "No Interest";
        return switch (state) {
            case NO_INTEREST -> "No Recorded Interest";
            case FAMILY_A_INTERESTED -> "Family A Interested";
            case FAMILY_B_INTERESTED -> "Family B Interested";
            case BOTH_INTERESTED_VALIDATION_REQUIRED -> "Both Interested (Validation Required)";
            case AUTHORIZATION_PENDING -> "Wali / Consent Pending";
            case ELIGIBLE_FOR_FORMAL -> "Verified Mutual Interest (Eligible)";
            case FORMAL_LINKED -> "Formal Proposal Linked";
            case INTEREST_WITHDRAWN -> "Interest / Consent Withdrawn";
            case ONE_SIDE_REJECTED -> "Declined by One Family";
            case BLOCKED_OR_INELIGIBLE -> "Blocked / Ineligible";
        };
    }

    public static String toCustomerLabel(MutualInterestState state) {
        if (state == null) return "No Interest";
        return switch (state) {
            case NO_INTEREST -> "Not Expressed";
            case FAMILY_A_INTERESTED, FAMILY_B_INTERESTED -> "One-Sided Interest";
            case BOTH_INTERESTED_VALIDATION_REQUIRED, AUTHORIZATION_PENDING -> "Guardian Consent Pending";
            case ELIGIBLE_FOR_FORMAL -> "Mutual Interest Verified";
            case FORMAL_LINKED -> "Formal Rishta Active";
            case INTEREST_WITHDRAWN -> "Interest Withdrawn";
            case ONE_SIDE_REJECTED -> "Declined";
            case BLOCKED_OR_INELIGIBLE -> "Unavailable";
        };
    }

    private String toCustomerSummary(MutualInterestState state, SideInterestDecision myDecision, SideInterestDecision otherDecision) {
        return switch (state) {
            case ELIGIBLE_FOR_FORMAL -> "Both families have verified mutual interest. You can proceed to a formal Rishta.";
            case FORMAL_LINKED -> "A formal Rishta / proposal is already active between both families.";
            case AUTHORIZATION_PENDING -> myDecision == SideInterestDecision.INTERESTED && otherDecision == SideInterestDecision.INTERESTED
                    ? "Both families showed interest; guardian/Wali authorization is required before formal progression."
                    : "Guardian authorization is pending.";
            case INTEREST_WITHDRAWN -> "Interest or guardian consent has been withdrawn for this match.";
            case ONE_SIDE_REJECTED -> "This match was declined by one family.";
            case BLOCKED_OR_INELIGIBLE -> "This profile is currently unavailable.";
            case FAMILY_A_INTERESTED, FAMILY_B_INTERESTED -> myDecision == SideInterestDecision.INTERESTED
                    ? "Your family has expressed interest. Awaiting the other family's response."
                    : "The other family has shown interest. Review carefully and confirm with Wali approval.";
            default -> "No interest confirmed yet.";
        };
    }
}
