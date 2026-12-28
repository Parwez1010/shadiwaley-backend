package com.shadiwaley.server.rishtapipeline.application.service;

import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RishtaPipelinePermissionService {

    private static final List<CrmCaseStatus> ACTIVE_CASE_STATUSES = List.of(
            CrmCaseStatus.OPEN,
            CrmCaseStatus.IN_PROGRESS,
            CrmCaseStatus.WAITING_FOR_FAMILY,
            CrmCaseStatus.WAITING_FOR_INTERNAL_REVIEW
    );

    private final EmployeeAccountRepository employeeAccountRepository;
    private final CrmCaseRepository crmCaseRepository;

    public EmployeeAccount getCurrentEmployee() {
        return employeeAccountRepository.findById(AuthUser.getCurrentActorId())
                .orElseThrow(() -> new AccessDeniedException("Employee not found"));
    }

    public boolean isSuperAdmin(EmployeeAccount employee) {
        return employee != null && employee.getRole() == EmployeeRole.SUPER_ADMIN;
    }

    public boolean isAdmin(EmployeeAccount employee) {
        return employee.getRole() == EmployeeRole.SUPER_ADMIN
                || employee.getRole() == EmployeeRole.ADMIN;
    }

    public boolean isOpsManager(EmployeeAccount employee) {
        return employee.getRole() == EmployeeRole.OPS_MANAGER;
    }

    public boolean isPortfolioWideViewer(EmployeeAccount employee) {
        return isAdmin(employee) || isOpsManager(employee);
    }

    public boolean isCurrentViewerOpsManager() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null
                || !(auth.getDetails() instanceof com.shadiwaley.server.security.ActorType actorType)
                || actorType != com.shadiwaley.server.security.ActorType.EMPLOYEE) {
            return false;
        }
        try {
            return isOpsManager(getCurrentEmployee());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void assertCanViewProposal(Proposal proposal) {
        EmployeeAccount employee = getCurrentEmployee();

        if (isPortfolioWideViewer(employee)) {
            return;
        }

        if (employee.getRole() != EmployeeRole.CRM_AGENT) {
            throw new AccessDeniedException("Access denied");
        }

        if (proposal.getCrmCase() != null) {
            if (proposal.getCrmCase().getAssignedEmployee() != null
                    && proposal.getCrmCase().getAssignedEmployee().getId().equals(employee.getId())) {
                return;
            }
            throw new AccessDeniedException("You can only access assigned proposals");
        }

        // For customer-originated proposals with no linked CrmCase, check if either side's active case is assigned to this agent
        if (hasAssignedActiveCaseForProfile(proposal.getFromProfile().getUserAccount().getId(), employee.getId())
                || hasAssignedActiveCaseForProfile(proposal.getToProfile().getUserAccount().getId(), employee.getId())) {
            return;
        }

        throw new AccessDeniedException("Proposal is unassigned or outside your assigned portfolio");
    }

    public void assertCanUpdateProposal(Proposal proposal) {
        EmployeeAccount employee = getCurrentEmployee();
        if (isOpsManager(employee)) {
            throw new AccessDeniedException("OPS_MANAGER has read-only access to pipeline proposals");
        }
        assertCanViewProposal(proposal);
    }

    public void assertCanAssignProposal(Proposal proposal, UUID targetEmployeeId) {
        EmployeeAccount employee = getCurrentEmployee();

        if (isAdmin(employee)) {
            return;
        }

        if (employee.getRole() != EmployeeRole.CRM_AGENT) {
            throw new AccessDeniedException("Only Super Admin, Admin, or CRM Agent can claim or assign proposals");
        }

        UUID effectiveTargetId = targetEmployeeId != null ? targetEmployeeId : employee.getId();
        if (!employee.getId().equals(effectiveTargetId)) {
            throw new AccessDeniedException("CRM agents can only claim proposals for themselves");
        }

        EmployeeAccount currentOwner = proposal.getCrmCase() != null
                ? proposal.getCrmCase().getAssignedEmployee()
                : null;
        if (currentOwner != null && !currentOwner.getId().equals(employee.getId())) {
            throw new LifecycleConflictException(
                    "PROPOSAL_ALREADY_CLAIMED",
                    "Proposal is already claimed by " + currentOwner.getFullName()
            );
        }
    }

    private boolean hasAssignedActiveCaseForProfile(UUID userId, UUID employeeId) {
        return crmCaseRepository.findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(userId, ACTIVE_CASE_STATUSES)
                .map(c -> c.getAssignedEmployee() != null && c.getAssignedEmployee().getId().equals(employeeId))
                .orElse(false);
    }

    public void assertCanReviewRishtaRequest(RishtaRequest request) {
        EmployeeAccount employee = getCurrentEmployee();
        if (isOpsManager(employee)) {
            throw new AccessDeniedException("OPS_MANAGER has read-only access to paused rishta requests");
        }
        if (isAdmin(employee)) {
            return;
        }
        if (employee.getRole() != EmployeeRole.CRM_AGENT) {
            throw new AccessDeniedException("Access denied");
        }
        UUID senderUserId = request.getSenderUser() != null ? request.getSenderUser().getId() : null;
        UUID receiverUserId = request.getReceiverUser() != null ? request.getReceiverUser().getId() : null;
        if ((senderUserId != null && hasAssignedActiveCaseForProfile(senderUserId, employee.getId()))
                || (receiverUserId != null && hasAssignedActiveCaseForProfile(receiverUserId, employee.getId()))) {
            return;
        }
        throw new AccessDeniedException("Rishta request is outside your assigned portfolio");
    }
}