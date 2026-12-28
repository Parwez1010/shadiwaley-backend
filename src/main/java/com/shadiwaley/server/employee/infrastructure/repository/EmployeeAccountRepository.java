package com.shadiwaley.server.employee.infrastructure.repository;

import com.shadiwaley.server.employee.domain.EmployeeAccountStatus;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.domain.EmployeeStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeAccountRepository extends JpaRepository<EmployeeAccount, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EmployeeAccount e WHERE e.id = :id")
    Optional<EmployeeAccount> findByIdForUpdate(@Param("id") UUID id);

    Optional<EmployeeAccount> findByBusinessId(String businessId);

    Optional<EmployeeAccount> findByBusinessIdIgnoreCase(String businessId);

    Optional<EmployeeAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<EmployeeAccount> findByDeletedAtIsNullOrderByCreatedAtDesc();

    List<EmployeeAccount> findByStatusAndDeletedAtIsNullOrderByCreatedAtDesc(EmployeeStatus status);

    List<EmployeeAccount> findByRoleAndDeletedAtIsNullOrderByCreatedAtDesc(EmployeeRole role);

    List<EmployeeAccount> findByRoleAndStatusAndAccountStatusAndDeletedAtIsNullOrderByFullNameAsc(
            EmployeeRole role,
            EmployeeStatus status,
            EmployeeAccountStatus accountStatus
    );

    List<EmployeeAccount> findByAssignedDistrictIgnoreCaseAndDeletedAtIsNullOrderByCreatedAtDesc(String assignedDistrict);

    long countByAccountStatus(
            com.shadiwaley.server.employee.domain.EmployeeAccountStatus accountStatus
    );
    long countByRole(com.shadiwaley.server.employee.domain.EmployeeRole role);

    List<EmployeeAccount>
    findByRoleInAndStatusAndDeletedAtIsNullOrderByFullNameAsc(
            List<EmployeeRole> roles,
            EmployeeStatus status
    );
}