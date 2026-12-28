package com.shadiwaley.server.rishtapipeline.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.crm.application.service.CrmCaseHandoffService;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishtapipeline.dto.response.BulkAssignPipelineResponse.ItemResult;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Isolates each bulk assignment item inside its own transaction so that a single
 * capacity or validation failure does not roll back other valid assignments.
 */
@Service
@RequiredArgsConstructor
public class RishtaPipelineBulkAssignItemExecutor {

    private final ProposalRepository proposalRepository;
    private final EmployeeAccountRepository employeeAccountRepository;
    private final CrmCaseHandoffService crmCaseHandoffService;
    private final AuditLogService auditLogService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ItemResult assignSingleProposal(
            UUID proposalId,
            UUID targetEmployeeId,
            UUID actorEmployeeId,
            String note,
            String reasonCode,
            boolean requireUnassigned,
            UUID expectedPreviousOwnerId
    ) {
        Proposal proposal = proposalRepository.findByIdForUpdate(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found: " + proposalId));
        EmployeeAccount targetOwner = employeeAccountRepository.findByIdForUpdate(targetEmployeeId)
                .orElseThrow(() -> new EntityNotFoundException("Target employee not found: " + targetEmployeeId));
        EmployeeAccount actor = employeeAccountRepository.findById(actorEmployeeId)
                .orElseThrow(() -> new EntityNotFoundException("Acting employee not found: " + actorEmployeeId));

        EmployeeAccount previousOwner = proposal.getCrmCase() != null ? proposal.getCrmCase().getAssignedEmployee() : null;
        CrmCase updatedCase = crmCaseHandoffService.assignProposalOwnerForBulk(
                proposal,
                targetOwner,
                actor,
                note,
                requireUnassigned,
                expectedPreviousOwnerId,
                reasonCode,
                true
        );

        proposal.setLastUpdatedByEmployee(actor);
        proposal.setLastUpdatedByName(actor.getFullName());
        proposal.setLastUpdatedByActorType(LifecycleActorType.EMPLOYEE);
        proposal.setLastUpdatedAt(Instant.now());
        proposalRepository.saveAndFlush(proposal);

        String resolvedReason = reasonCode != null && !reasonCode.isBlank() ? reasonCode : "MANUAL_BULK";
        auditLogService.record(
                AuditAction.PIPELINE_BULK_ASSIGNED,
                AuditEntityType.PROPOSAL,
                proposal.getId(),
                "[" + resolvedReason + "] Assigned proposal owner to " + targetOwner.getFullName(),
                String.format(
                        "{\"reason\":\"%s\",\"actor\":\"%s\",\"actorId\":\"%s\",\"previousOwnerId\":%s,\"newOwnerId\":\"%s\",\"crmCaseId\":\"%s\"}",
                        escapeJson(resolvedReason),
                        escapeJson(actor.getFullName()),
                        actor.getId(),
                        previousOwner != null ? "\"" + previousOwner.getId() + "\"" : "null",
                        targetOwner.getId(),
                        updatedCase.getId()
                )
        );

        return ItemResult.builder()
                .proposalId(proposal.getId())
                .businessId(proposal.getBusinessId())
                .success(true)
                .message("Assigned to " + targetOwner.getFullName())
                .assignedEmployeeId(targetOwner.getId())
                .assignedEmployeeName(targetOwner.getFullName())
                .build();
    }

    public ItemResult mapFailure(UUID proposalId, String businessId, Throwable ex) {
        String code = "ASSIGN_FAILED";
        String msg = ex.getMessage() != null ? ex.getMessage() : "Unable to assign proposal";
        if (ex instanceof LifecycleConflictException lce) {
            code = lce.getCode() != null ? lce.getCode() : "CONFLICT";
        } else if (ex instanceof EntityNotFoundException) {
            code = "NOT_FOUND";
        } else if (ex instanceof IllegalArgumentException) {
            code = "INVALID_REQUEST";
        }
        return ItemResult.builder()
                .proposalId(proposalId)
                .businessId(businessId)
                .success(false)
                .errorCode(code)
                .message(msg)
                .build();
    }

    private String escapeJson(String raw) {
        if (raw == null) return "";
        return raw.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
