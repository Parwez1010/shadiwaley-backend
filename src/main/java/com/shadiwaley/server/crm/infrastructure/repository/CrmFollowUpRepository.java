package com.shadiwaley.server.crm.infrastructure.repository;

import com.shadiwaley.server.crm.domain.CrmFollowUpStatus;
import com.shadiwaley.server.crm.domain.CrmFollowUpChannel;
import com.shadiwaley.server.crm.infrastructure.entity.CrmFollowUp;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CrmFollowUpRepository extends JpaRepository<CrmFollowUp, UUID> {

    Optional<CrmFollowUp> findFirstByCrmCaseIdAndProposalIsNullAndStatusAndScheduledAtAndChannelAndPurposeOrderById(
            UUID caseId, CrmFollowUpStatus status, Instant scheduledAt, CrmFollowUpChannel channel, String purpose);

    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM crm_operations_relationship r
                WHERE r.id = :proposalId AND r.outcome = 'ACTIVE' AND NOT r.blocked AND NOT r.paused
                  AND r.mutual_state <> 'INTEREST_WITHDRAWN'
                  AND r.status IN ('SENT', 'VIEWED', 'INTERESTED', 'SHORTLISTED', 'MEETING_DISCUSSION', 'ACCEPTED')
            )
            """, nativeQuery = true)
    boolean proposalAllowsFollowUp(UUID proposalId);

    Optional<CrmFollowUp> findByBusinessId(String businessId);

    Optional<CrmFollowUp> findByBusinessIdIgnoreCase(String businessId);

    long countByStatus(CrmFollowUpStatus status);

    long countByCrmCaseAssignedEmployeeIdAndStatus(UUID assignedEmployeeId, CrmFollowUpStatus status);

    List<CrmFollowUp> findByAssignedEmployeeIdAndStatusOrderByScheduledAtAsc(
            UUID assignedEmployeeId,
            CrmFollowUpStatus status
    );

    List<CrmFollowUp> findByStatusAndScheduledAtBeforeOrderByScheduledAtAsc(
            CrmFollowUpStatus status,
            Instant before
    );
    List<CrmFollowUp> findByCrmCaseIdOrderByScheduledAtDesc(UUID crmCaseId);

    List<CrmFollowUp> findByCrmCaseIdAndStatusOrderByScheduledAtAsc(UUID crmCaseId, CrmFollowUpStatus status);

    List<CrmFollowUp> findTop10ByStatusAndScheduledAtBetweenOrderByScheduledAtAsc(
            CrmFollowUpStatus status,
            Instant start,
            Instant end
    );

    List<CrmFollowUp> findTop10ByStatusAndScheduledAtBeforeOrderByScheduledAtAsc(
            CrmFollowUpStatus status,
            Instant now
    );

    List<CrmFollowUp> findTop10ByCrmCaseAssignedEmployeeIdAndStatusAndScheduledAtBetweenOrderByScheduledAtAscIdAsc(
            UUID employeeId,
            CrmFollowUpStatus status,
            Instant start,
            Instant end
    );

    List<CrmFollowUp> findTop10ByCrmCaseAssignedEmployeeIdAndStatusAndScheduledAtBeforeOrderByScheduledAtAscIdAsc(
            UUID employeeId,
            CrmFollowUpStatus status,
            Instant now
    );

    @Query("""
            SELECT f FROM CrmFollowUp f
            LEFT JOIN f.proposal p
            WHERE f.status = :status
              AND f.scheduledAt BETWEEN :start AND :end
              AND (:employeeId IS NULL OR f.crmCase.assignedEmployee.id = :employeeId)
              AND f.crmCase.status NOT IN (
                  com.shadiwaley.server.crm.domain.CrmCaseStatus.CLOSED,
                  com.shadiwaley.server.crm.domain.CrmCaseStatus.RESOLVED
              )
              AND (p IS NULL OR (
                  p.paused = false
                  AND p.status NOT IN (
                      com.shadiwaley.server.proposal.domain.ProposalStatus.REJECTED,
                      com.shadiwaley.server.proposal.domain.ProposalStatus.CANCELLED,
                      com.shadiwaley.server.proposal.domain.ProposalStatus.NOT_INTERESTED,
                      com.shadiwaley.server.proposal.domain.ProposalStatus.EXPIRED
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState rms
                      WHERE rms.proposal.id = p.id
                        AND rms.relationshipOutcome IN (
                            com.shadiwaley.server.milestone.domain.RelationshipOutcome.SUCCESSFULLY_COMPLETED,
                            com.shadiwaley.server.milestone.domain.RelationshipOutcome.BROKEN_CANCELLED,
                            com.shadiwaley.server.milestone.domain.RelationshipOutcome.WITHDRAWN_OR_CLOSED
                        )
                  )
              ))
            ORDER BY f.scheduledAt ASC, f.id ASC
            """)
    List<CrmFollowUp> findActiveFollowUpsDueBetween(
            @Param("employeeId") UUID employeeId,
            @Param("status") CrmFollowUpStatus status,
            @Param("start") Instant start,
            @Param("end") Instant end,
            Pageable pageable
    );

    @Query("""
            SELECT f FROM CrmFollowUp f
            LEFT JOIN f.proposal p
            WHERE f.status = :status
              AND f.scheduledAt < :before
              AND (:employeeId IS NULL OR f.crmCase.assignedEmployee.id = :employeeId)
              AND f.crmCase.status NOT IN (
                  com.shadiwaley.server.crm.domain.CrmCaseStatus.CLOSED,
                  com.shadiwaley.server.crm.domain.CrmCaseStatus.RESOLVED
              )
              AND (p IS NULL OR (
                  p.paused = false
                  AND p.status NOT IN (
                      com.shadiwaley.server.proposal.domain.ProposalStatus.REJECTED,
                      com.shadiwaley.server.proposal.domain.ProposalStatus.CANCELLED,
                      com.shadiwaley.server.proposal.domain.ProposalStatus.NOT_INTERESTED,
                      com.shadiwaley.server.proposal.domain.ProposalStatus.EXPIRED
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState rms
                      WHERE rms.proposal.id = p.id
                        AND rms.relationshipOutcome IN (
                            com.shadiwaley.server.milestone.domain.RelationshipOutcome.SUCCESSFULLY_COMPLETED,
                            com.shadiwaley.server.milestone.domain.RelationshipOutcome.BROKEN_CANCELLED,
                            com.shadiwaley.server.milestone.domain.RelationshipOutcome.WITHDRAWN_OR_CLOSED
                        )
                  )
              ))
            ORDER BY f.scheduledAt ASC, f.id ASC
            """)
    List<CrmFollowUp> findActiveFollowUpsBefore(
            @Param("employeeId") UUID employeeId,
            @Param("status") CrmFollowUpStatus status,
            @Param("before") Instant before,
            Pageable pageable
    );

    Optional<CrmFollowUp> findTopByProposal_IdOrderByScheduledAtDesc(UUID proposalId);

    List<CrmFollowUp> findByProposal_IdOrderByScheduledAtDesc(UUID proposalId);

    List<CrmFollowUp> findByProposal_IdInOrderByScheduledAtDesc(Collection<UUID> proposalIds);
}
