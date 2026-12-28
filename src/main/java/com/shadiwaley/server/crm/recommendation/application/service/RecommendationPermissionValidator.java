package com.shadiwaley.server.crm.recommendation.application.service;

import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.security.AuthUser;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RecommendationPermissionValidator {

    private final EmployeeAccountRepository employeeAccountRepository;
    private final CrmCaseRepository crmCaseRepository;

    public EmployeeAccount getCurrentEmployeeOrThrow() {
        EmployeeAccount employee = getCurrentEmployeeOrNull();
        if (employee == null) {
            throw new EntityNotFoundException("Authenticated employee account not found");
        }
        return employee;
    }

    public EmployeeAccount getCurrentEmployeeOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return null;
        }

        try {
            UUID actorId = AuthUser.getCurrentActorId();
            Optional<EmployeeAccount> byId = employeeAccountRepository.findById(actorId);
            if (byId.isPresent()) {
                return byId.get();
            }
        } catch (Exception ignored) {
        }

        String principal = authentication.getName();
        if (principal != null) {
            try {
                UUID principalId = UUID.fromString(principal);
                Optional<EmployeeAccount> byPrincipalId = employeeAccountRepository.findById(principalId);
                if (byPrincipalId.isPresent()) {
                    return byPrincipalId.get();
                }
            } catch (Exception ignored) {
            }

            if (principal.contains("@")) {
                return employeeAccountRepository
                        .findByEmailIgnoreCase(principal.trim().toLowerCase())
                        .orElse(null);
            }
        }

        return null;
    }

    public void assertCanManageRecommendations(CrmCase crmCase) {
        EmployeeAccount employee = getCurrentEmployeeOrThrow();

        if (employee.getRole() == EmployeeRole.SUPER_ADMIN || employee.getRole() == EmployeeRole.ADMIN) {
            return;
        }

        if (employee.getRole() == EmployeeRole.CRM_AGENT) {
            if (crmCase != null) {
                if (crmCase.getAssignedEmployee() == null
                        || !Objects.equals(crmCase.getAssignedEmployee().getId(), employee.getId())) {
                    throw new AccessDeniedException("CRM agent can only manage recommendations for their assigned cases");
                }
            }
            return;
        }

        throw new AccessDeniedException("You do not have permission to manage CRM recommendations");
    }

    public void assertCanAccessCustomerAndCase(UserProfile customerProfile, CrmCase crmCase) {
        if (customerProfile == null) {
            throw new IllegalArgumentException("Customer profile must be specified");
        }

        if (crmCase != null) {
            if (crmCase.getUserProfile() == null || !Objects.equals(crmCase.getUserProfile().getId(), customerProfile.getId())) {
                throw new AccessDeniedException(String.format(
                        "CRM case %s does not belong to customer profile %s",
                        crmCase.getId(), customerProfile.getId()
                ));
            }
        }

        EmployeeAccount employee = getCurrentEmployeeOrThrow();

        if (employee.getRole() == EmployeeRole.SUPER_ADMIN || employee.getRole() == EmployeeRole.ADMIN) {
            return;
        }

        if (employee.getRole() == EmployeeRole.CRM_AGENT) {
            if (crmCase != null) {
                if (crmCase.getAssignedEmployee() == null
                        || !Objects.equals(crmCase.getAssignedEmployee().getId(), employee.getId())) {
                    throw new AccessDeniedException("CRM agent can only manage recommendations for their assigned cases");
                }
            } else {
                // If crmCase is not explicitly provided, verify that the CRM agent has an assigned case for this customer profile
                boolean hasAssignedCase = crmCaseRepository.existsByAssignedEmployeeIdAndUserProfileId(
                        employee.getId(),
                        customerProfile.getId()
                );
                if (!hasAssignedCase) {
                    throw new AccessDeniedException(String.format(
                            "CRM agent %s has no assigned CRM case for customer profile %s",
                            employee.getId(), customerProfile.getId()
                    ));
                }
            }
            return;
        }

        throw new AccessDeniedException("You do not have permission to manage CRM recommendations");
    }

    public void assertCanViewCustomerAndCase(UserProfile customerProfile, CrmCase crmCase) {
        if (customerProfile == null) {
            throw new IllegalArgumentException("Customer profile must be specified");
        }
        EmployeeAccount employee = getCurrentEmployeeOrThrow();
        if (employee.getRole() == EmployeeRole.OPS_MANAGER) {
            if (crmCase != null && (crmCase.getUserProfile() == null
                    || !Objects.equals(crmCase.getUserProfile().getId(), customerProfile.getId()))) {
                throw new AccessDeniedException(String.format(
                        "CRM case %s does not belong to customer profile %s",
                        crmCase.getId(), customerProfile.getId()
                ));
            }
            return;
        }
        assertCanAccessCustomerAndCase(customerProfile, crmCase);
    }
}
