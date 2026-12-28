package com.shadiwaley.server.mutualinterest.application.service;

import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.recommendation.application.service.RecommendationPermissionValidator;
import com.shadiwaley.server.crm.recommendation.infrastructure.repository.CrmMatchRecommendationRepository;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.dto.ConvertMutualInterestRequest;
import com.shadiwaley.server.mutualinterest.dto.MutualInterestPairResponse;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.mutualinterest.infrastructure.repository.MatchInterestPairRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.application.service.ProposalDispatchService;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.dto.request.SendProposalRequest;
import com.shadiwaley.server.proposal.dto.response.ProposalResponse;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MutualInterestConversionService {

    private final MatchInterestPairRepository pairRepository;
    private final CrmCaseRepository crmCaseRepository;
    private final ProposalRepository proposalRepository;
    private final CrmMatchRecommendationRepository recommendationRepository;
    private final FamilyConsentService familyConsentService;
    private final RecommendationPermissionValidator permissionValidator;
    private final ProposalDispatchService proposalDispatchService;
    private final MutualInterestService mutualInterestService;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    @Transactional
    public MutualInterestPairResponse convertMutualPairToFormalProposal(
            UUID pairId,
            ConvertMutualInterestRequest request
    ) {
        MatchInterestPair pair = pairRepository.findByIdWithDetails(pairId)
                .orElseThrow(() -> new EntityNotFoundException("Mutual interest pair not found: " + pairId));

        UserProfile profileA = pair.getProfileA();
        UserProfile profileB = pair.getProfileB();
        assertAdminOrAssignedAgentAccess(profileA, profileB);

        // Re-evaluate live state before conversion
        pair = mutualInterestService.getOrCreateAndEvaluate(profileA.getId(), profileB.getId());

        if (pair.getMutualState() == MutualInterestState.FORMAL_LINKED && pair.getFormalProposal() != null) {
            return mutualInterestService.toAdminResponse(pair);
        }

        if (pair.getMutualState() == MutualInterestState.BLOCKED_OR_INELIGIBLE) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_BLOCKED",
                    pair.getLastStateReason() != null ? pair.getLastStateReason() : "Pair is blocked or ineligible"
            );
        }

        if (pair.getMutualState() == MutualInterestState.INTEREST_WITHDRAWN
                || pair.getMutualState() == MutualInterestState.ONE_SIDE_REJECTED) {
            throw new LifecycleConflictException(
                    "MUTUAL_INTEREST_NOT_ELIGIBLE",
                    "Cannot convert pair to formal proposal: " + pair.getLastStateReason()
            );
        }

        if (pair.getMutualState() == MutualInterestState.AUTHORIZATION_PENDING
                || pair.getMutualState() == MutualInterestState.BOTH_INTERESTED_VALIDATION_REQUIRED) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    pair.getLastStateReason()
            );
        }

        if (pair.getMutualState() != MutualInterestState.ELIGIBLE_FOR_FORMAL) {
            throw new LifecycleConflictException(
                    "MUTUAL_INTEREST_REQUIRED",
                    "Both families must confirm mutual interest and valid Wali authorization before mutual conversion. Current state: "
                            + pair.getMutualState()
            );
        }

        Optional<Proposal> existingActive = proposalRepository.findActiveByProfilePair(
                profileA.getId(),
                profileB.getId(),
                ProposalTransitionPolicy.ACTIVE_STATUSES
        ).stream().findFirst();

        Proposal proposal;
        if (existingActive.isPresent()) {
            proposal = existingActive.get();
            if (proposal.isPaused()) {
                throw new LifecycleConflictException(
                        "PROPOSAL_PAUSED",
                        "This proposal is currently paused because one of these families entered another confirmed rishta."
                );
            }
        } else {
            if (profileAvailabilityService != null) {
                profileAvailabilityService.assertProfilesAvailableForMatchmaking(profileA.getId(), profileB.getId(), false);
            }
            UserProfile initiator = determineInitiator(pair);
            UserProfile recipient = Objects.equals(initiator.getId(), profileA.getId()) ? profileB : profileA;
            CrmCase activeCase = initiator.getUserAccount() != null
                    ? crmCaseRepository.findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(
                            initiator.getUserAccount().getId(),
                            List.of(CrmCaseStatus.OPEN,
                                    CrmCaseStatus.IN_PROGRESS,
                                    CrmCaseStatus.WAITING_FOR_FAMILY,
                                    CrmCaseStatus.WAITING_FOR_INTERNAL_REVIEW)
                    ).orElse(null)
                    : null;

            FamilyConsentAuthorization initiatorAuth = familyConsentService
                    .findLatestActiveAuthorizationForPair(initiator.getId(), recipient.getId())
                    .orElse(null);

            SendProposalRequest sendReq = new SendProposalRequest();
            sendReq.setFromProfileId(initiator.getId());
            sendReq.setToProfileId(recipient.getId());
            sendReq.setCrmCaseId(activeCase != null ? activeCase.getId() : null);
            sendReq.setDispatchChannel(request != null && request.getDispatchChannel() != null
                    ? request.getDispatchChannel()
                    : ProposalDispatchChannel.WHATSAPP_MANUAL);
            sendReq.setSourceType(ProposalSourceType.FIND_MATCHES);
            sendReq.setNote(request != null ? request.getNote() : "Converted from verified mutual interest " + pair.getBusinessId());
            sendReq.setShareProfilePhoto(request != null && request.isShareProfilePhoto());
            if (initiatorAuth != null) {
                sendReq.setWaliAuthorizationConfirmed(true);
                sendReq.setGuardianName(initiatorAuth.getGuardianName());
                sendReq.setGuardianRelation(initiatorAuth.getGuardianRelation());
                sendReq.setAuthorizationSource(initiatorAuth.getEvidenceSource().name());
                sendReq.setEvidenceReference(initiatorAuth.getEvidenceReference());
                sendReq.setConsentScope(initiatorAuth.getConsentScope());
            }

            ProposalResponse dispatched = proposalDispatchService.sendProposal(sendReq);
            proposal = proposalRepository.findById(dispatched.getProposalId())
                    .orElseThrow(() -> new EntityNotFoundException("Dispatched proposal not found"));
        }

        pair.setFormalProposal(proposal);
        if (pair.getRecAToB() != null && pair.getRecAToB().getFormalProposal() == null) {
            pair.getRecAToB().setFormalProposal(proposal);
            recommendationRepository.save(pair.getRecAToB());
        }
        if (pair.getRecBToA() != null && pair.getRecBToA().getFormalProposal() == null) {
            pair.getRecBToA().setFormalProposal(proposal);
            recommendationRepository.save(pair.getRecBToA());
        }
        pairRepository.saveAndFlush(pair);
        return mutualInterestService.getAdminPairView(profileA.getId(), profileB.getId());
    }

    private UserProfile determineInitiator(MatchInterestPair pair) {
        Instant aTime = pair.getSideADecidedAt();
        Instant bTime = pair.getSideBDecidedAt();
        if (aTime != null && (bTime == null || !aTime.isAfter(bTime))) {
            return pair.getProfileA();
        }
        return pair.getProfileB();
    }

    private void assertAdminOrAssignedAgentAccess(UserProfile first, UserProfile second) {
        try {
            permissionValidator.assertCanAccessCustomerAndCase(first, null);
        } catch (org.springframework.security.access.AccessDeniedException ex) {
            permissionValidator.assertCanAccessCustomerAndCase(second, null);
        }
    }
}
