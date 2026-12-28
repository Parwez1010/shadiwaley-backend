package com.shadiwaley.server.proposal.application.service;

import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.ProposalDirection;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.dto.response.*;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.entity.ProposalStatusHistory;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalStatusHistoryRepository;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhase;
import com.shadiwaley.server.rishtapipeline.infrastructure.entity.ProposalLifecyclePhaseView;
import com.shadiwaley.server.rishtapipeline.infrastructure.repository.ProposalLifecyclePhaseRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProposalQueryService {

    private final ProposalRepository proposalRepository;
    private final ProposalStatusHistoryRepository proposalStatusHistoryRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final ProposalPermissionService permissionService;
    private final RishtaPipelinePermissionService pipelinePermissionService;
    private final ProposalTransitionPolicy transitionPolicy;
    private ProposalLifecyclePhaseRepository proposalLifecyclePhaseRepository;

    @Autowired(required = false)
    public void setProposalLifecyclePhaseRepository(ProposalLifecyclePhaseRepository proposalLifecyclePhaseRepository) {
        this.proposalLifecyclePhaseRepository = proposalLifecyclePhaseRepository;
    }

    @Transactional(readOnly = true)
    public ProposalPageResponse getProposals(
            UUID profileId,
            UUID crmCaseId,
            ProposalStatus status,
            ProposalDirection direction,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Direction.DESC, "dispatchedAt")
        );

        Page<Proposal> result = proposalRepository.findAll(
                specification(profileId, crmCaseId, status, direction),
                pageable
        );

        java.util.Map<UUID, ProposalLifecyclePhaseView> phaseByProposal =
                (proposalLifecyclePhaseRepository == null || result.getContent().isEmpty())
                        ? java.util.Map.of()
                        : proposalLifecyclePhaseRepository
                                .findByProposalIdIn(result.getContent().stream().map(Proposal::getId).toList())
                                .stream()
                                .collect(java.util.stream.Collectors.toMap(
                                        ProposalLifecyclePhaseView::getProposalId,
                                        v -> v,
                                        (a, b) -> a
                                ));

        return ProposalPageResponse.builder()
                .proposals(result.getContent().stream()
                        .map(p -> toListItem(p, phaseByProposal.get(p.getId())))
                        .toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public ProposalDetailResponse getProposalDetail(UUID proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        pipelinePermissionService.assertCanViewProposal(proposal);

        return ProposalDetailResponse.builder()
                .proposal(toProposalResponse(proposal))
                .fromProfile(toMiniProfile(proposal.getFromProfile()))
                .toProfile(toMiniProfile(proposal.getToProfile()))
                .statusHistory(
                        proposalStatusHistoryRepository
                                .findByProposalIdOrderByCreatedAtAsc(proposal.getId())
                                .stream()
                                .map(this::toHistoryResponse)
                                .toList()
                )
                .build();
    }

    private Specification<Proposal> specification(
            UUID profileId,
            UUID crmCaseId,
            ProposalStatus status,
            ProposalDirection direction
    ) {
        return (root, query, cb) -> {
            Predicate predicate = cb.conjunction();

            if (profileId != null) {
                if (direction == ProposalDirection.SENT_FROM_PROFILE) {
                    predicate = cb.and(predicate, cb.equal(root.get("fromProfile").get("id"), profileId));
                } else if (direction == ProposalDirection.RECEIVED_BY_PROFILE) {
                    predicate = cb.and(predicate, cb.equal(root.get("toProfile").get("id"), profileId));
                } else {
                    predicate = cb.and(
                            predicate,
                            cb.or(
                                    cb.equal(root.get("fromProfile").get("id"), profileId),
                                    cb.equal(root.get("toProfile").get("id"), profileId)
                            )
                    );
                }
            }

            if (crmCaseId != null) {
                predicate = cb.and(predicate, cb.equal(root.get("crmCase").get("id"), crmCaseId));
            }

            if (status != null) {
                predicate = cb.and(predicate, cb.equal(root.get("status"), status));
            }

            return predicate;
        };
    }

    private ProposalListItemResponse toListItem(Proposal proposal, ProposalLifecyclePhaseView phaseView) {
        UserProfile from = proposal.getFromProfile();
        UserProfile to = proposal.getToProfile();

        ParentProfile toParent = parentProfileRepository
                .findByUserAccountId(to.getUserAccount().getId())
                .orElse(null);

        RishtaLifecyclePhase resolvedPhase = phaseView != null
                ? phaseView.getLifecyclePhase()
                : resolveFallbackLifecyclePhase(proposal);
        boolean paused = phaseView != null ? phaseView.isPaused() : proposal.isPaused();

        return ProposalListItemResponse.builder()
                .proposalId(proposal.getId())
                .businessId(proposal.getBusinessId())
                .proposalBusinessId(proposal.getBusinessId())
                .fromProfileId(from.getId())
                .fromProfileBusinessId(from.getDisplayId())
                .toProfileId(to.getId())
                .toProfileBusinessId(to.getDisplayId())
                .fromCandidateName(from.getCandidateFirstName())
                .toCandidateName(to.getCandidateFirstName())
                .fromSide(from.getUserAccount().getSide() != null ? from.getUserAccount().getSide().name() : null)
                .toSide(to.getUserAccount().getSide() != null ? to.getUserAccount().getSide().name() : null)
                .toParentName(toParent != null ? toParent.getParentName() : null)
                .toParentPhone(toParent != null ? toParent.getParentPhone() : null)
                .toDistrict(toParent != null ? toParent.getDistrict() : null)
                .toCaste(toParent != null ? toParent.getCaste() : null)
                .toMaslak(toParent != null ? toParent.getMaslak() : null)
                .matchScore(proposal.getMatchScore())
                .status(proposal.getStatus())
                .lifecyclePhase(resolvedPhase)
                .lifecyclePhaseLabel(resolvedPhase.label())
                .paused(paused)
                .pausedReason(proposal.getPausedReason())
                .dispatchChannel(proposal.getDispatchChannel())
                .note(proposal.getNote())
                .dispatchedByName(proposal.getDispatchedByName())
                .dispatchedAt(proposal.getDispatchedAt())
                .lastUpdatedAt(proposal.getLastUpdatedAt())
                .build();
    }

    private RishtaLifecyclePhase resolveFallbackLifecyclePhase(Proposal proposal) {
        if (proposal.getStatus() == ProposalStatus.ACCEPTED) {
            return RishtaLifecyclePhase.CONFIRMED;
        }
        if (proposal.getStatus() != null && transitionPolicy.isTerminal(proposal.getStatus())) {
            return RishtaLifecyclePhase.CLOSED;
        }
        return RishtaLifecyclePhase.ACTIVE;
    }

    private ProposalResponse toProposalResponse(Proposal proposal) {
        return ProposalResponse.builder()
                .proposalId(proposal.getId())
                .businessId(proposal.getBusinessId())
                .proposalBusinessId(proposal.getBusinessId())
                .fromProfileId(proposal.getFromProfile().getId())
                .fromProfileBusinessId(proposal.getFromProfile().getDisplayId())
                .toProfileId(proposal.getToProfile().getId())
                .toProfileBusinessId(proposal.getToProfile().getDisplayId())
                .crmCaseId(proposal.getCrmCase() != null ? proposal.getCrmCase().getId() : null)
                .crmCaseBusinessId(proposal.getCrmCase() != null ? proposal.getCrmCase().getBusinessId() : null)
                .rishtaRequestId(proposal.getRishtaRequest() != null ? proposal.getRishtaRequest().getId() : null)
                .rishtaRequestBusinessId(proposal.getRishtaRequest() != null ? proposal.getRishtaRequest().getBusinessId() : null)
                .status(proposal.getStatus())
                .dispatchChannel(proposal.getDispatchChannel())
                .sourceType(proposal.getSourceType())
                .note(proposal.getNote())
                .matchScore(proposal.getMatchScore())
                .shareProfilePhoto(proposal.isShareProfilePhoto())
                .dispatchedByName(proposal.getDispatchedByName())
                .dispatchedAt(proposal.getDispatchedAt())
                .lastUpdatedByActorType(proposal.getLastUpdatedByActorType())
                .lastUpdatedByName(proposal.getLastUpdatedByName())
                .lastUpdatedAt(proposal.getLastUpdatedAt())
                .allowedNextStatuses(transitionPolicy.allowedTargets(proposal.getStatus()))
                .terminal(transitionPolicy.isTerminal(proposal.getStatus()))
                .build();
    }

    private ProposalMiniProfileResponse toMiniProfile(UserProfile profile) {
        ParentProfile parent = parentProfileRepository
                .findByUserAccountId(profile.getUserAccount().getId())
                .orElse(null);

        return ProposalMiniProfileResponse.builder()
                .profileId(profile.getId())
                .candidateName(profile.getCandidateFirstName())
                .side(profile.getUserAccount().getSide() != null ? profile.getUserAccount().getSide().name() : null)
                .age(
                        profile.getCandidateAge() != null
                                ? Integer.valueOf(profile.getCandidateAge())
                                : null
                )                .district(parent != null ? parent.getDistrict() : null)
                .caste(parent != null ? parent.getCaste() : null)
                .maslak(parent != null ? parent.getMaslak() : null)
                .build();
    }

    private ProposalStatusHistoryResponse toHistoryResponse(ProposalStatusHistory history) {
        return ProposalStatusHistoryResponse.builder()
                .status(history.getStatus())
                .note(history.getNote())
                .actorName(history.getActorName())
                .actorType(history.getActorType())
                .createdAt(history.getCreatedAt())
                .build();
    }
}