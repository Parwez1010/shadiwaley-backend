package com.shadiwaley.server.crm.infrastructure.repository;

import com.shadiwaley.server.crm.domain.CrmCasePriority;
import com.shadiwaley.server.crm.domain.CrmCaseStage;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CrmCaseRepository extends JpaRepository<CrmCase, UUID>, JpaSpecificationExecutor<CrmCase> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CrmCase c where c.id = :caseId")
    Optional<CrmCase> lockForFollowUpCreation(UUID caseId);

    @Query(value = """
            SELECT c.*
            FROM crm_case c
            WHERE c.user_account_id IN (:userIds)
              AND c.id = (
                  SELECT latest.id FROM crm_case latest
                  WHERE latest.user_account_id = c.user_account_id
                  ORDER BY latest.updated_at DESC, latest.id DESC LIMIT 1
              )
            """, nativeQuery = true)
    List<CrmCase> findLatestByUserIds(Collection<UUID> userIds);

    Optional<CrmCase> findByBusinessId(String businessId);

    Optional<CrmCase> findByBusinessIdIgnoreCase(String businessId);

    long countByStatus(CrmCaseStatus status);

    long countByAssignedEmployeeIdAndStatus(UUID employeeId, CrmCaseStatus status);

    List<CrmCase> findTop20ByStatusOrderByUpdatedAtDesc(CrmCaseStatus status);

    Optional<CrmCase> findTopByUserAccountIdOrderByUpdatedAtDesc(UUID userAccountId);

    Optional<CrmCase> findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(
            UUID userAccountId,
            Collection<CrmCaseStatus> statuses
    );

    long countByAssignedEmployeeId(UUID assignedEmployeeId);

    long countByAssignedEmployeeIsNull();

    long countByPriority(CrmCasePriority priority);

    long countByStage(CrmCaseStage stage);

    List<CrmCase> findTop10ByAssignedEmployeeIsNullOrderByCreatedAtDesc();

    List<CrmCase> findTop10ByNextFollowUpAtBetweenOrderByNextFollowUpAtAsc(
            Instant start,
            Instant end
    );

    List<CrmCase> findTop10ByNextFollowUpAtBeforeOrderByNextFollowUpAtAsc(
            Instant instant
    );

    long countByClosedAtBetween(Instant start, Instant end);

    long countByAssignedEmployeeIdAndClosedAtBetween(
            UUID employeeId,
            Instant start,
            Instant end
    );

    long countByAssignedEmployeeIdAndStage(UUID employeeId, CrmCaseStage stage);

    long countByAssignedEmployeeIdAndPriority(UUID employeeId, CrmCasePriority priority);

    List<CrmCase> findTop10ByAssignedEmployeeIdAndNextFollowUpAtBetweenOrderByNextFollowUpAtAsc(
            UUID employeeId,
            Instant start,
            Instant end
    );

    List<CrmCase> findTop10ByAssignedEmployeeIdAndNextFollowUpAtBeforeOrderByNextFollowUpAtAsc(
            UUID employeeId,
            Instant instant
    );

    boolean existsByAssignedEmployeeIdAndUserProfileId(UUID employeeId, UUID userProfileId);

    long countByAssignedEmployeeIdAndStatusIn(UUID employeeId, Collection<CrmCaseStatus> statuses);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE CrmCase c
            SET c.assignedEmployee = :owner,
                c.status = CASE
                    WHEN c.status = com.shadiwaley.server.crm.domain.CrmCaseStatus.OPEN
                    THEN com.shadiwaley.server.crm.domain.CrmCaseStatus.IN_PROGRESS
                    ELSE c.status
                END,
                c.updatedAt = :now,
                c.version = COALESCE(c.version, 0) + 1
            WHERE c.id = :caseId AND c.assignedEmployee IS NULL
            """)
    int claimUnassignedCaseAtomically(
            @Param("caseId") UUID caseId,
            @Param("owner") EmployeeAccount owner,
            @Param("now") Instant now
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE CrmCase c
            SET c.assignedEmployee = :newOwner,
                c.status = CASE
                    WHEN c.status = com.shadiwaley.server.crm.domain.CrmCaseStatus.OPEN
                    THEN com.shadiwaley.server.crm.domain.CrmCaseStatus.IN_PROGRESS
                    ELSE c.status
                END,
                c.updatedAt = :now,
                c.version = COALESCE(c.version, 0) + 1
            WHERE c.id = :caseId AND c.assignedEmployee.id = :expectedPreviousOwnerId
            """)
    int reassignOwnedCaseAtomically(
            @Param("caseId") UUID caseId,
            @Param("expectedPreviousOwnerId") UUID expectedPreviousOwnerId,
            @Param("newOwner") EmployeeAccount newOwner,
            @Param("now") Instant now
    );

    @Query("""
            SELECT c.assignedEmployee.id, COUNT(c.id)
            FROM CrmCase c
            WHERE c.assignedEmployee IS NOT NULL
              AND c.status IN :statuses
            GROUP BY c.assignedEmployee.id
            """)
    List<Object[]> countActiveCasesGroupedByEmployee(
            @Param("statuses") Collection<CrmCaseStatus> statuses
    );
}
