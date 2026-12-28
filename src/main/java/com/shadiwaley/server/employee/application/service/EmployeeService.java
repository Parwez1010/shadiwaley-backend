package com.shadiwaley.server.employee.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.domain.EmployeeStatus;
import com.shadiwaley.server.employee.dto.request.CreateEmployeeRequest;
import com.shadiwaley.server.employee.dto.request.UpdateEmployeeRequest;
import com.shadiwaley.server.employee.dto.request.UpdateEmployeeStatusRequest;
import com.shadiwaley.server.employee.dto.response.CreateEmployeeResponse;
import com.shadiwaley.server.employee.dto.response.EmployeeResponse;
import com.shadiwaley.server.employee.dto.response.ResetPasswordResponse;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Service
@RequiredArgsConstructor
public class EmployeeService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String TEMP_PASSWORD_CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789@#$";

    private final EmployeeAccountRepository employeeAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeMapper employeeMapper;
    private  final AuditLogService auditLogService;

    @Transactional
    public CreateEmployeeResponse createEmployee(CreateEmployeeRequest request) {
        if (employeeAccountRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new IllegalArgumentException("An employee with this email already exists");
        }

        if (request.getRole() == EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Super admin cannot be created from this API");
        }


        EmployeeAccount employee = new EmployeeAccount();
        employee.setFullName(request.getFullName());
        employee.setEmail(request.getEmail().toLowerCase().trim());
        employee.setPhone(request.getPhone());
        employee.setPasswordHash(
                passwordEncoder.encode(request.getPassword())
        );

        employee.setMustChangePassword(false);
        employee.setPasswordChangedAt(Instant.now());
        employee.setRole(request.getRole());
        employee.setStatus(EmployeeStatus.ACTIVE);
        employee.setAssignedDistrict(request.getAssignedDistrict());
        employee.setAssignedLanguages(normalizeLanguages(request.getAssignedLanguages()));
        employee.setBaseSalary(request.getBaseSalary());
        employee.setIncentivePerDispatch(defaultIfNull(request.getIncentivePerDispatch(), 500));
        employee.setIncentivePerEngagement(defaultIfNull(request.getIncentivePerEngagement(), 2000));
        employee.setJoiningDate(request.getJoiningDate());
        employee.setEmergencyContact(request.getEmergencyContact());
        employee.setNotes(request.getNotes());

        /*
         * Email integration will be added later.
         * For now, Super Admin can reset password and share temporary password manually.
         */
        EmployeeAccount saved = employeeAccountRepository.save(employee);

        auditLogService.record(
                AuditAction.EMPLOYEE_CREATED,
                AuditEntityType.EMPLOYEE_ACCOUNT,
                saved.getId(),
                "Employee created: " + saved.getEmail()
        );


        return CreateEmployeeResponse.builder()
                .employeeId(saved.getId())
                .businessId(saved.getBusinessId())
                .fullName(saved.getFullName())
                .email(saved.getEmail())
                .role(saved.getRole())
                .mustChangePassword(true)
                .build();
    }

    public List<EmployeeResponse> getEmployees() {
        boolean opsManagerOnly = isOpsManagerOnlyCaller();
        return employeeAccountRepository.findByDeletedAtIsNullOrderByCreatedAtDesc()
                .stream()
                .map(employee -> opsManagerOnly
                        ? employeeMapper.toDirectoryResponse(employee)
                        : employeeMapper.toResponse(employee))
                .toList();
    }

    private boolean isOpsManagerOnlyCaller() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) {
            return false;
        }
        boolean hasOps = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_OPS_MANAGER".equals(a.getAuthority()));
        boolean hasAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()) || "ROLE_ADMIN".equals(a.getAuthority()));
        return hasOps && !hasAdmin;
    }

    @Transactional
    public EmployeeResponse updateEmployee(UUID employeeId, UpdateEmployeeRequest request) {
        EmployeeAccount employee = getEmployee(employeeId);

        if (employee.getRole() == EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Super admin cannot be modified from this API");
        }

        employeeAccountRepository.findByEmailIgnoreCase(request.getEmail())
                .ifPresent(existing -> {
                    if (!existing.getId().equals(employeeId)) {
                        throw new IllegalArgumentException("Another employee already uses this email");
                    }
                });

        employee.setFullName(request.getFullName());
        employee.setEmail(request.getEmail().toLowerCase().trim());
        employee.setPhone(request.getPhone());
        employee.setRole(request.getRole());
        employee.setStatus(request.getStatus());
        employee.setAssignedDistrict(request.getAssignedDistrict());
        employee.setAssignedLanguages(normalizeLanguages(request.getAssignedLanguages()));
        employee.setBaseSalary(request.getBaseSalary());
        employee.setIncentivePerDispatch(defaultIfNull(request.getIncentivePerDispatch(), 500));
        employee.setIncentivePerEngagement(defaultIfNull(request.getIncentivePerEngagement(), 2000));
        employee.setJoiningDate(request.getJoiningDate());
        employee.setEmergencyContact(request.getEmergencyContact());
        employee.setNotes(request.getNotes());

        EmployeeAccount saved = employeeAccountRepository.save(employee);
        auditLogService.record(
                AuditAction.EMPLOYEE_UPDATED,
                AuditEntityType.EMPLOYEE_ACCOUNT,
                saved.getId(),
                "Employee details updated"
        );

        return employeeMapper.toResponse(saved);
    }

    @Transactional
    public EmployeeResponse updateStatus(UUID employeeId, UpdateEmployeeStatusRequest request) {
        EmployeeAccount employee = getEmployee(employeeId);

        if (employee.getRole() == EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Super admin status cannot be changed from this API");
        }

        employee.setStatus(request.getStatus());

        EmployeeAccount saved = employeeAccountRepository.save(employee);
        auditLogService.record(
                AuditAction.EMPLOYEE_STATUS_CHANGED,
                AuditEntityType.EMPLOYEE_ACCOUNT,
                saved.getId(),
                "Employee status changed to " + saved.getStatus()
        );

        return employeeMapper.toResponse(saved);
    }

    @Transactional
    public ResetPasswordResponse resetPassword(UUID employeeId) {
        EmployeeAccount employee = getEmployee(employeeId);

        if (employee.getRole() == EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Super admin password cannot be reset from this API");
        }

        String temporaryPassword = generateTemporaryPassword();

        employee.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        employee.setMustChangePassword(true);
        employee.setPasswordChangedAt(null);
        employee.setFailedLoginAttempts(0);
        employee.setLockedUntil(null);

        employeeAccountRepository.save(employee);
        auditLogService.record(
                AuditAction.EMPLOYEE_PASSWORD_RESET,
                AuditEntityType.EMPLOYEE_ACCOUNT,
                employee.getId(),
                "Employee password reset by admin"
        );

        return ResetPasswordResponse.builder()
                .employeeId(employee.getId())
                .email(employee.getEmail())
                .temporaryPassword(temporaryPassword)
                .mustChangePassword(true)
                .build();
    }

    @Transactional
    public void deactivateEmployee(UUID employeeId) {
        EmployeeAccount employee = getEmployee(employeeId);

        if (employee.getRole() == EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Super admin cannot be deleted from this API");
        }

        employee.setStatus(EmployeeStatus.TERMINATED);
        employee.setDeletedAt(Instant.now());

        employeeAccountRepository.save(employee);
        auditLogService.record(
                AuditAction.EMPLOYEE_DEACTIVATED,
                AuditEntityType.EMPLOYEE_ACCOUNT,
                employee.getId(),
                "Employee deactivated"
        );
    }

    private EmployeeAccount getEmployee(UUID employeeId) {
        EmployeeAccount employee = employeeAccountRepository.findById(employeeId)
                .orElseThrow(() -> new IllegalArgumentException("Employee not found"));

        if (employee.getDeletedAt() != null) {
            throw new IllegalArgumentException("Employee has already been deactivated");
        }

        return employee;
    }

    private Integer defaultIfNull(Integer value, Integer defaultValue) {
        return value == null ? defaultValue : value;
    }

    private String normalizeLanguages(String value) {
        return com.shadiwaley.server.crm.application.service.CrmCaseHandoffService.normalizeLanguagesCsv(value);
    }

    private String generateTemporaryPassword() {
        StringBuilder password = new StringBuilder();

        for (int i = 0; i < 12; i++) {
            password.append(TEMP_PASSWORD_CHARS.charAt(
                    SECURE_RANDOM.nextInt(TEMP_PASSWORD_CHARS.length())
            ));
        }

        password.append("1a");

        return password.toString();
    }
}