package com.shadiwaley.server.proposal.application.service;

import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.dto.request.UpdateProposalStatusRequest;
import com.shadiwaley.server.proposal.dto.response.ProposalStatusUpdateResponse;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProposalStatusService {

    private final ProposalRepository proposalRepository;
    private final ProposalPermissionService permissionService;
    private final RishtaPipelinePermissionService pipelinePermissionService;
    private final ProposalLifecycleService proposalLifecycleService;

    @Transactional
    public ProposalStatusUpdateResponse updateStatus(
            UUID proposalId,
            UpdateProposalStatusRequest request
    ) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        pipelinePermissionService.assertCanUpdateProposal(proposal);
        EmployeeAccount actor = permissionService.getCurrentEmployeeOrThrow();

        ProposalLifecycleService.TransitionResult result = proposalLifecycleService.applyTransition(
                proposal,
                ProposalLifecycleService.TransitionCommand.builder()
                        .proposalId(proposalId)
                        .targetStatus(request.getStatus())
                        .note(request.getNote())
                        .actorType(LifecycleActorType.EMPLOYEE)
                        .actorEmployee(actor)
                        .actorDisplayName(actor.getFullName())
                        .pipelineContext(false)
                        .syncLinkedRishtaRequest(true)
                        .recipientWaliAuthorizationConfirmed(request.getRecipientWaliAuthorizationConfirmed())
                        .recipientGuardianName(request.getRecipientGuardianName())
                        .recipientGuardianRelation(request.getRecipientGuardianRelation())
                        .recipientAuthorizationSource(request.getRecipientAuthorizationSource())
                        .recipientEvidenceReference(request.getRecipientEvidenceReference())
                        .recipientConsentScope(request.getRecipientConsentScope())
                        .superAdminOverrideLock(request.isSuperAdminOverrideLock())
                        .lockOverrideReason(request.getLockOverrideReason())
                        .build()
        );

        Proposal saved = result.proposal();

        return ProposalStatusUpdateResponse.builder()
                .proposalId(saved.getId())
                .status(saved.getStatus())
                .note(request.getNote())
                .updatedByName(saved.getLastUpdatedByName() != null ? saved.getLastUpdatedByName() : actor.getFullName())
                .updatedAt(result.updatedAt())
                .build();
    }
}