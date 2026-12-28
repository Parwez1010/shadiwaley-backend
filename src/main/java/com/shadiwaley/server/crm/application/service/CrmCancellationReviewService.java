package com.shadiwaley.server.crm.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import com.shadiwaley.server.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CrmCancellationReviewService {
    private final NamedParameterJdbcTemplate jdbc;
    private final RishtaPipelinePermissionService permissions;
    private final AuditLogService audit;

    public record Review(UUID proposalId, String proposalBusinessId, String cancellationReference,
                         String status, UUID reviewedBy, String reviewerName, OffsetDateTime reviewedAt,
                         String internalNote, boolean canAcknowledge) {}

    @Transactional(readOnly = true)
    public Review get(UUID proposalId) {
        return find(proposalId, currentEmployee());
    }

    @Transactional
    public Review acknowledge(UUID proposalId, String cancellationReference, String note) {
        EmployeeAccount employee = currentEmployee();
        // Serialize acknowledgements for the relationship and read its current cancellation after locking.
        jdbc.query("SELECT id FROM proposal WHERE id = :id FOR UPDATE",
                new MapSqlParameterSource("id", proposalId), (row, index) -> row.getObject(1, UUID.class));
        Review current = find(proposalId, employee);
        if (!current.cancellationReference().equals(cancellationReference)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The cancellation changed. Reload the review.");
        }
        if (current.reviewedAt() != null) {
            return current;
        }
        int inserted = jdbc.update("""
                INSERT INTO crm_cancellation_review (proposal_id, cancellation_reference, reviewed_by, internal_note)
                VALUES (:id, :reference, :employee, :note)
                ON CONFLICT (proposal_id, cancellation_reference) DO NOTHING
                """, new MapSqlParameterSource("id", proposalId)
                .addValue("reference", cancellationReference).addValue("employee", employee.getId())
                .addValue("note", note == null || note.isBlank() ? null : note.strip()));
        if (inserted == 1) {
            audit.record(AuditAction.CRM_CANCELLATION_REVIEWED, AuditEntityType.PROPOSAL, proposalId,
                    "Acknowledged cancellation review for " + cancellationReference);
        }
        Review saved = find(proposalId, employee);
        if (!saved.cancellationReference().equals(cancellationReference)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The cancellation changed. Reload the review.");
        }
        return saved;
    }

    private EmployeeAccount currentEmployee() {
        if (!AuthUser.isEmployee()) {
            throw new AccessDeniedException("Employee access required");
        }
        return permissions.getCurrentEmployee();
    }

    private Review find(UUID proposalId, EmployeeAccount employee) {
        return jdbc.query("""
                SELECT work.business_id, work.employee_id, work.alternate_employee_id,
                       cancellation.cancellation_reference, review.reviewed_by, reviewer.full_name,
                       review.reviewed_at, review.internal_note
                FROM crm_current_cancellation cancellation
                JOIN crm_operations_work work ON work.proposal_id = cancellation.proposal_id
                    AND work.category = 'CLOSURE_REVIEW'
                LEFT JOIN crm_cancellation_review review ON review.proposal_id = cancellation.proposal_id
                    AND review.cancellation_reference = cancellation.cancellation_reference
                LEFT JOIN employee_account reviewer ON reviewer.id = review.reviewed_by
                WHERE cancellation.proposal_id = :id
                """, new MapSqlParameterSource("id", proposalId), (row, index) -> {
            UUID owner = row.getObject("employee_id", UUID.class);
            UUID alternate = row.getObject("alternate_employee_id", UUID.class);
            boolean assigned = employee.getId().equals(owner) || employee.getId().equals(alternate);
            boolean allowed = switch (employee.getRole()) {
                case SUPER_ADMIN, ADMIN, OPS_MANAGER -> true;
                case CRM_AGENT -> assigned;
                default -> false;
            };
            if (!allowed) {
                throw new AccessDeniedException("Cancellation review is outside your assignment");
            }
            OffsetDateTime reviewedAt = row.getObject("reviewed_at", OffsetDateTime.class);
            return new Review(proposalId, row.getString("business_id"), row.getString("cancellation_reference"),
                    reviewedAt == null ? "REVIEW_PENDING" : "REVIEWED",
                    row.getObject("reviewed_by", UUID.class), row.getString("full_name"), reviewedAt,
                    row.getString("internal_note"), reviewedAt == null);
        }).stream().findFirst().orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No cancellation review for this relationship"));
    }
}
