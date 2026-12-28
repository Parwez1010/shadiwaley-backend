package com.shadiwaley.server.rishtapipeline.infrastructure.repository;

import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.domain.CrmFollowUpStatus;
import com.shadiwaley.server.milestone.domain.EngagementState;
import com.shadiwaley.server.milestone.domain.MilestonePipelineFilter;
import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.NikahVerificationStatus;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.revenue.domain.RevenuePaymentStatus;
import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhase;
import com.shadiwaley.server.rishtapipeline.infrastructure.entity.ProposalLifecyclePhaseView;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class RishtaPipelineQueryRepository {

    public record SummaryBucket(RishtaLifecyclePhase lifecyclePhase, boolean paused,
                                ProposalStatus status, RelationshipOutcome outcome, NikahState nikahState,
                                NikahVerificationStatus verification, boolean verifiedAtRecorded,
                                EngagementState engagementState, boolean unassigned, long count) {
        public SummaryBucket(RishtaLifecyclePhase lifecyclePhase, boolean paused,
                             ProposalStatus status, RelationshipOutcome outcome, NikahState nikahState,
                             NikahVerificationStatus verification, boolean verifiedAtRecorded, long count) {
            this(lifecyclePhase, paused, status, outcome, nikahState, verification, verifiedAtRecorded,
                    null, false, count);
        }
    }

    public record PipelineQueryFilter(
            String search,
            List<ProposalStatus> statuses,
            UUID scopedAgentEmployeeId,
            UUID crmEmployeeId,
            Boolean unassignedOnly,
            ProposalSourceType sourceType,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            RevenuePaymentStatus paymentStatus,
            SubscriptionStatus subscriptionStatus,
            Boolean overdueOnly,
            Instant fromDate,
            Instant toDate,
            String sort,
            MilestonePipelineFilter milestoneFilter,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly,
            Boolean needsReconciliationOnly,
            Collection<UUID> flaggedProposalIds
    ) {
        public PipelineQueryFilter(
                String search,
                List<ProposalStatus> statuses,
                UUID scopedAgentEmployeeId,
                UUID crmEmployeeId,
                Boolean unassignedOnly,
                ProposalSourceType sourceType,
                UUID fromProfileId,
                UUID toProfileId,
                String district,
                String side,
                String planCode,
                RevenuePaymentStatus paymentStatus,
                SubscriptionStatus subscriptionStatus,
                Boolean overdueOnly,
                Instant fromDate,
                Instant toDate,
                String sort,
                MilestonePipelineFilter milestoneFilter,
                RishtaLifecyclePhase phase,
                Boolean pausedOnly
        ) {
            this(
                    search, statuses, scopedAgentEmployeeId, crmEmployeeId,
                    unassignedOnly, sourceType, fromProfileId, toProfileId,
                    district, side, planCode, paymentStatus, subscriptionStatus,
                    overdueOnly, fromDate, toDate, sort, milestoneFilter, phase, pausedOnly,
                    null, null
            );
        }

        public PipelineQueryFilter(
                String search,
                List<ProposalStatus> statuses,
                UUID scopedAgentEmployeeId,
                UUID crmEmployeeId,
                Boolean unassignedOnly,
                ProposalSourceType sourceType,
                UUID fromProfileId,
                UUID toProfileId,
                String district,
                String side,
                String planCode,
                RevenuePaymentStatus paymentStatus,
                SubscriptionStatus subscriptionStatus,
                Boolean overdueOnly,
                Instant fromDate,
                Instant toDate,
                String sort,
                MilestonePipelineFilter milestoneFilter
        ) {
            this(
                    search, statuses, scopedAgentEmployeeId, crmEmployeeId,
                    unassignedOnly, sourceType, fromProfileId, toProfileId,
                    district, side, planCode, paymentStatus, subscriptionStatus,
                    overdueOnly, fromDate, toDate, sort, milestoneFilter, null, null
            );
        }

        public PipelineQueryFilter(
                String search,
                List<ProposalStatus> statuses,
                UUID scopedAgentEmployeeId,
                UUID crmEmployeeId,
                Boolean unassignedOnly,
                ProposalSourceType sourceType,
                UUID fromProfileId,
                UUID toProfileId,
                String district,
                String side,
                String planCode,
                RevenuePaymentStatus paymentStatus,
                SubscriptionStatus subscriptionStatus,
                Boolean overdueOnly,
                Instant fromDate,
                Instant toDate,
                String sort
        ) {
            this(
                    search, statuses, scopedAgentEmployeeId, crmEmployeeId,
                    unassignedOnly, sourceType, fromProfileId, toProfileId,
                    district, side, planCode, paymentStatus, subscriptionStatus,
                    overdueOnly, fromDate, toDate, sort, null, null, null
            );
        }
    }

    private static final List<CrmCaseStatus> ACTIVE_CASE_STATUSES = List.of(
            CrmCaseStatus.OPEN,
            CrmCaseStatus.IN_PROGRESS,
            CrmCaseStatus.WAITING_FOR_FAMILY,
            CrmCaseStatus.WAITING_FOR_INTERNAL_REVIEW
    );

    @PersistenceContext
    private EntityManager entityManager;

    public Page<Proposal> search(PipelineQueryFilter filter, Pageable pageable) {
        Map<String, Object> params = new HashMap<>();
        String whereClause = buildWhereClause(filter, params);
        String orderByClause = resolveOrderByClause(filter.sort());

        String dataJpql = """
                SELECT p
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                LEFT JOIN FETCH p.fromProfile fp
                LEFT JOIN FETCH fp.userAccount fu
                LEFT JOIN FETCH p.toProfile tp
                LEFT JOIN FETCH tp.userAccount tu
                LEFT JOIN FETCH p.crmCase c
                LEFT JOIN FETCH c.assignedEmployee ae
                LEFT JOIN FETCH p.rishtaRequest rr
                """ + whereClause + " " + orderByClause;

        String countJpql = """
                SELECT COUNT(p.id)
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                LEFT JOIN p.fromProfile fp
                LEFT JOIN fp.userAccount fu
                LEFT JOIN p.toProfile tp
                LEFT JOIN tp.userAccount tu
                LEFT JOIN p.crmCase c
                LEFT JOIN c.assignedEmployee ae
                LEFT JOIN p.rishtaRequest rr
                """ + whereClause;

        TypedQuery<Long> countQuery = entityManager.createQuery(countJpql, Long.class);
        params.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();

        if (total == 0) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        TypedQuery<Proposal> dataQuery = entityManager.createQuery(dataJpql, Proposal.class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        List<Proposal> rows = dataQuery.getResultList();
        return new PageImpl<>(rows, pageable, total);
    }

    public List<SummaryBucket> summarize(PipelineQueryFilter filter) {
        Map<String, Object> params = new HashMap<>();
        String whereClause = buildWhereClause(filter, params);
        String jpql = """
                SELECT plp.lifecyclePhase, plp.paused, p.status, m.relationshipOutcome, m.nikahState, m.nikahVerificationStatus,
                       CASE WHEN m.nikahVerifiedAt IS NOT NULL THEN true ELSE false END,
                       m.engagementState,
                       CASE WHEN (p.crmCase IS NULL OR c.assignedEmployee IS NULL) THEN true ELSE false END,
                       COUNT(p.id)
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                LEFT JOIN p.fromProfile fp
                LEFT JOIN fp.userAccount fu
                LEFT JOIN p.toProfile tp
                LEFT JOIN tp.userAccount tu
                LEFT JOIN p.crmCase c
                LEFT JOIN RelationshipMilestoneState m ON m.proposal.id = p.id
                """ + whereClause + """
                 GROUP BY plp.lifecyclePhase, plp.paused, p.status, m.relationshipOutcome, m.nikahState, m.nikahVerificationStatus,
                          CASE WHEN m.nikahVerifiedAt IS NOT NULL THEN true ELSE false END,
                          m.engagementState,
                          CASE WHEN (p.crmCase IS NULL OR c.assignedEmployee IS NULL) THEN true ELSE false END
                """;
        TypedQuery<Object[]> query = entityManager.createQuery(jpql, Object[].class);
        params.forEach(query::setParameter);
        return query.getResultList().stream()
                .map(row -> new SummaryBucket(
                        (RishtaLifecyclePhase) row[0],
                        Boolean.TRUE.equals(row[1]),
                        (ProposalStatus) row[2],
                        (RelationshipOutcome) row[3],
                        (NikahState) row[4],
                        (NikahVerificationStatus) row[5],
                        Boolean.TRUE.equals(row[6]),
                        (EngagementState) row[7],
                        Boolean.TRUE.equals(row[8]),
                        (Long) row[9]))
                .toList();
    }

    public long countOverdue(PipelineQueryFilter filter, Instant now) {
        Map<String, Object> params = new HashMap<>();
        String whereClause = buildWhereClause(filter, params);
        String jpql = """
                SELECT COUNT(p.id)
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                LEFT JOIN p.fromProfile fp
                LEFT JOIN fp.userAccount fu
                LEFT JOIN p.toProfile tp
                LEFT JOIN tp.userAccount tu
                LEFT JOIN p.crmCase c
                """ + whereClause + """
                 AND EXISTS (
                     SELECT f.id FROM CrmFollowUp f
                     WHERE f.proposal.id = p.id AND f.scheduledAt < :now
                       AND f.status IN :openStatuses
                       AND f.scheduledAt = (SELECT MAX(latest.scheduledAt)
                                            FROM CrmFollowUp latest WHERE latest.proposal.id = p.id)
                 )
                """;
        TypedQuery<Long> query = entityManager.createQuery(jpql, Long.class);
        params.forEach(query::setParameter);
        query.setParameter("now", now);
        query.setParameter("openStatuses", List.of(CrmFollowUpStatus.SCHEDULED, CrmFollowUpStatus.MISSED));
        return query.getSingleResult();
    }

    public List<UUID> findMatchingIds(PipelineQueryFilter filter, int limit) {
        Map<String, Object> params = new HashMap<>();
        String whereClause = buildWhereClause(filter, params);
        String orderByClause = resolveOrderByClause(filter.sort());
        String jpql = """
                SELECT p.id
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                LEFT JOIN p.fromProfile fp
                LEFT JOIN fp.userAccount fu
                LEFT JOIN p.toProfile tp
                LEFT JOIN tp.userAccount tu
                LEFT JOIN p.crmCase c
                LEFT JOIN c.assignedEmployee ae
                LEFT JOIN p.rishtaRequest rr
                """ + whereClause + " " + orderByClause;
        TypedQuery<UUID> query = entityManager.createQuery(jpql, UUID.class);
        params.forEach(query::setParameter);
        query.setMaxResults(Math.max(1, limit));
        return query.getResultList();
    }

    public long countMatching(PipelineQueryFilter filter) {
        Map<String, Object> params = new HashMap<>();
        String whereClause = buildWhereClause(filter, params);
        String jpql = """
                SELECT COUNT(p.id)
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                LEFT JOIN p.fromProfile fp
                LEFT JOIN fp.userAccount fu
                LEFT JOIN p.toProfile tp
                LEFT JOIN tp.userAccount tu
                LEFT JOIN p.crmCase c
                LEFT JOIN c.assignedEmployee ae
                LEFT JOIN p.rishtaRequest rr
                """ + whereClause;
        TypedQuery<Long> query = entityManager.createQuery(jpql, Long.class);
        params.forEach(query::setParameter);
        return query.getSingleResult();
    }

    public List<Proposal> findOpenOwnedByEmployee(UUID employeeId, int limit) {
        String jpql = """
                SELECT p
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                JOIN p.crmCase c
                LEFT JOIN FETCH p.fromProfile fp
                LEFT JOIN FETCH p.toProfile tp
                WHERE c.assignedEmployee.id = :employeeId
                  AND plp.lifecyclePhase IN :openPhases
                ORDER BY p.updatedAt DESC, p.id DESC
                """;
        return entityManager.createQuery(jpql, Proposal.class)
                .setParameter("employeeId", employeeId)
                .setParameter("openPhases", List.of(RishtaLifecyclePhase.ACTIVE, RishtaLifecyclePhase.CONFIRMED))
                .setMaxResults(Math.max(1, limit))
                .getResultList();
    }

    public long countOpenOwnedByEmployee(UUID employeeId) {
        return entityManager.createQuery("""
                SELECT COUNT(p.id)
                FROM Proposal p
                JOIN ProposalLifecyclePhaseView plp ON plp.proposalId = p.id
                JOIN p.crmCase c
                WHERE c.assignedEmployee.id = :employeeId
                  AND plp.lifecyclePhase IN :openPhases
                """, Long.class)
                .setParameter("employeeId", employeeId)
                .setParameter("openPhases", List.of(RishtaLifecyclePhase.ACTIVE, RishtaLifecyclePhase.CONFIRMED))
                .getSingleResult();
    }

    private String buildWhereClause(PipelineQueryFilter filter, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder(" WHERE 1=1 ");

        if (filter.phase() != null) {
            if (filter.phase() == RishtaLifecyclePhase.MATCHING) {
                sb.append(" AND 1=0 ");
            } else {
                sb.append(" AND plp.lifecyclePhase = :lifecyclePhase ");
                params.put("lifecyclePhase", filter.phase());
                if (filter.phase() == RishtaLifecyclePhase.ACTIVE) {
                    boolean wantPaused = Boolean.TRUE.equals(filter.pausedOnly());
                    sb.append(" AND plp.paused = :pausedFlag ");
                    params.put("pausedFlag", wantPaused);
                } else if (filter.pausedOnly() != null) {
                    sb.append(" AND plp.paused = :pausedFlag ");
                    params.put("pausedFlag", filter.pausedOnly());
                }
            }
        } else if (filter.pausedOnly() != null) {
            sb.append(" AND plp.paused = :pausedFlag ");
            params.put("pausedFlag", filter.pausedOnly());
        }

        if (filter.statuses() != null && !filter.statuses().isEmpty()) {
            sb.append(" AND p.status IN :statuses ");
            params.put("statuses", filter.statuses());
        }

        if (filter.scopedAgentEmployeeId() != null) {
            sb.append("""
                     AND (
                         c.assignedEmployee.id = :scopedAgentId
                         OR (
                             p.crmCase IS NULL AND EXISTS (
                                 SELECT ac.id FROM CrmCase ac
                                 WHERE ac.assignedEmployee.id = :scopedAgentId
                                   AND ac.status IN :activeCaseStatuses
                                   AND (ac.userAccount.id = fu.id OR ac.userAccount.id = tu.id)
                             )
                         )
                     )
                    """);
            params.put("scopedAgentId", filter.scopedAgentEmployeeId());
            params.put("activeCaseStatuses", ACTIVE_CASE_STATUSES);
        } else {
            if (Boolean.TRUE.equals(filter.unassignedOnly())) {
                sb.append(" AND (p.crmCase IS NULL OR c.assignedEmployee IS NULL) ");
            } else if (filter.crmEmployeeId() != null) {
                sb.append(" AND c.assignedEmployee.id = :crmEmployeeId ");
                params.put("crmEmployeeId", filter.crmEmployeeId());
            }
        }

        if (filter.sourceType() != null) {
            sb.append(" AND p.sourceType = :sourceType ");
            params.put("sourceType", filter.sourceType());
        }

        if (filter.fromProfileId() != null) {
            sb.append(" AND fp.id = :fromProfileId ");
            params.put("fromProfileId", filter.fromProfileId());
        }

        if (filter.toProfileId() != null) {
            sb.append(" AND tp.id = :toProfileId ");
            params.put("toProfileId", filter.toProfileId());
        }

        if (hasText(filter.district())) {
            sb.append("""
                     AND EXISTS (
                         SELECT ppd.id FROM ParentProfile ppd
                         WHERE (ppd.userAccount.id = fu.id OR ppd.userAccount.id = tu.id)
                           AND LOWER(COALESCE(ppd.district, '')) = LOWER(:district)
                     )
                    """);
            params.put("district", filter.district().trim());
        }

        if (hasText(filter.side())) {
            sb.append("""
                     AND (
                         LOWER(CAST(fu.side AS string)) = LOWER(:side)
                         OR LOWER(CAST(tu.side AS string)) = LOWER(:side)
                     )
                    """);
            params.put("side", filter.side().trim());
        }

        if (filter.fromDate() != null) {
            sb.append(" AND p.createdAt >= :fromDate ");
            params.put("fromDate", filter.fromDate());
        }

        if (filter.toDate() != null) {
            sb.append(" AND p.createdAt <= :toDate ");
            params.put("toDate", filter.toDate());
        }

        if (hasText(filter.planCode()) || filter.paymentStatus() != null || filter.subscriptionStatus() != null) {
            sb.append(" AND EXISTS (SELECT fs.id FROM FamilySubscription fs WHERE fs.userAccount.id = fu.id AND fs.currentSubscription = true ");
            if (hasText(filter.planCode())) {
                sb.append(" AND (LOWER(fs.planCode) = LOWER(:planCode) OR LOWER(fs.planName) = LOWER(:planCode)) ");
                params.put("planCode", filter.planCode().trim());
            }
            if (filter.paymentStatus() != null) {
                sb.append(" AND fs.paymentStatus = :paymentStatus ");
                params.put("paymentStatus", filter.paymentStatus());
            }
            if (filter.subscriptionStatus() != null) {
                sb.append(" AND fs.subscriptionStatus = :subscriptionStatus ");
                params.put("subscriptionStatus", filter.subscriptionStatus());
            }
            sb.append(") ");
        }

        if (Boolean.TRUE.equals(filter.overdueOnly())) {
            sb.append("""
                     AND EXISTS (
                         SELECT fuo.id FROM CrmFollowUp fuo
                         WHERE fuo.proposal.id = p.id
                           AND fuo.scheduledAt < :overdueNow
                           AND (fuo.status IS NULL OR fuo.status <> :completedFollowUpStatus)
                           AND fuo.scheduledAt = (
                               SELECT MAX(fuo2.scheduledAt) FROM CrmFollowUp fuo2 WHERE fuo2.proposal.id = p.id
                           )
                     )
                    """);
            params.put("overdueNow", Instant.now());
            params.put("completedFollowUpStatus", CrmFollowUpStatus.COMPLETED);
        }

        if (filter.milestoneFilter() != null) {
            switch (filter.milestoneFilter()) {
                case ACTIVE_RELATIONSHIPS -> {
                    sb.append("""
                             AND p.status = :acceptedProposalStatus
                             AND NOT EXISTS (
                                 SELECT rms.id FROM RelationshipMilestoneState rms
                                 WHERE rms.proposal.id = p.id
                                   AND rms.relationshipOutcome IN :terminalOutcomes
                             )
                            """);
                    params.put("acceptedProposalStatus", ProposalStatus.ACCEPTED);
                    params.put("terminalOutcomes", List.of(
                            RelationshipOutcome.SUCCESSFULLY_COMPLETED,
                            RelationshipOutcome.BROKEN_CANCELLED,
                            RelationshipOutcome.WITHDRAWN_OR_CLOSED
                    ));
                }
                case ENGAGEMENT_STAGE -> {
                    sb.append("""
                             AND EXISTS (
                                 SELECT rms.id FROM RelationshipMilestoneState rms
                                 WHERE rms.proposal.id = p.id
                                   AND rms.engagementState IN :engagementActiveStates
                                   AND rms.relationshipOutcome = :activeOutcome
                             )
                            """);
                    params.put("engagementActiveStates", List.of(
                            EngagementState.ENGAGEMENT_BEING_DISCUSSED,
                            EngagementState.ENGAGEMENT_PROPOSED,
                            EngagementState.ENGAGEMENT_CONFIRMATION_PENDING,
                            EngagementState.ENGAGEMENT_DATE_FIXED,
                            EngagementState.ENGAGEMENT_POSTPONED,
                            EngagementState.ENGAGEMENT_COMPLETED
                    ));
                    params.put("activeOutcome", RelationshipOutcome.ACTIVE);
                }
                case ENGAGEMENT_FIXED -> {
                    sb.append("""
                             AND EXISTS (
                                 SELECT rms.id FROM RelationshipMilestoneState rms
                                 WHERE rms.proposal.id = p.id
                                   AND rms.engagementState = :engagementFixedState
                                   AND rms.relationshipOutcome = :activeOutcome
                             )
                            """);
                    params.put("engagementFixedState", EngagementState.ENGAGEMENT_DATE_FIXED);
                    params.put("activeOutcome", RelationshipOutcome.ACTIVE);
                }
                case NIKAH_SCHEDULED -> {
                    sb.append("""
                             AND EXISTS (
                                 SELECT rms.id FROM RelationshipMilestoneState rms
                                 WHERE rms.proposal.id = p.id
                                   AND rms.nikahState IN :nikahScheduledStates
                                   AND rms.relationshipOutcome = :activeOutcome
                             )
                            """);
                    params.put("nikahScheduledStates", List.of(
                            NikahState.NIKAH_PROPOSED,
                            NikahState.NIKAH_CONFIRMATION_PENDING,
                            NikahState.NIKAH_DATE_FIXED,
                            NikahState.NIKAH_POSTPONED
                    ));
                    params.put("activeOutcome", RelationshipOutcome.ACTIVE);
                }
                case NIKAH_VERIFICATION_PENDING -> {
                    sb.append("""
                             AND EXISTS (
                                 SELECT rms.id FROM RelationshipMilestoneState rms
                                 WHERE rms.proposal.id = p.id
                                   AND (
                                       rms.nikahState = :nikahReportedState
                                       OR rms.nikahVerificationStatus = :nikahPendingReviewStatus
                                   )
                                   AND rms.relationshipOutcome = :activeOutcome
                             )
                            """);
                    params.put("nikahReportedState", NikahState.NIKAH_VERIFICATION_PENDING);
                    params.put("nikahPendingReviewStatus", NikahVerificationStatus.PENDING_REVIEW);
                    params.put("activeOutcome", RelationshipOutcome.ACTIVE);
                }
                case SUCCESSFULLY_COMPLETED -> {
                    sb.append("""
                             AND EXISTS (
                                 SELECT rms.id FROM RelationshipMilestoneState rms
                                 WHERE rms.proposal.id = p.id
                                   AND rms.relationshipOutcome = :successOutcome
                             )
                            """);
                    params.put("successOutcome", RelationshipOutcome.SUCCESSFULLY_COMPLETED);
                }
                case BROKEN_CANCELLED -> {
                    sb.append("""
                             AND (
                                 p.status IN :brokenProposalStatuses
                                 OR EXISTS (
                                     SELECT rms.id FROM RelationshipMilestoneState rms
                                     WHERE rms.proposal.id = p.id
                                       AND rms.relationshipOutcome IN :brokenOutcomes
                                 )
                             )
                            """);
                    params.put("brokenProposalStatuses", List.of(
                            ProposalStatus.REJECTED,
                            ProposalStatus.CANCELLED,
                            ProposalStatus.NOT_INTERESTED,
                            ProposalStatus.EXPIRED
                    ));
                    params.put("brokenOutcomes", List.of(
                            RelationshipOutcome.BROKEN_CANCELLED,
                            RelationshipOutcome.WITHDRAWN_OR_CLOSED
                    ));
                }
                case OUTCOMES -> {
                    sb.append("""
                             AND (
                                 p.status IN :outcomeProposalStatuses
                                 OR EXISTS (
                                     SELECT rms.id FROM RelationshipMilestoneState rms
                                     WHERE rms.proposal.id = p.id
                                       AND rms.relationshipOutcome IN :allClosedOutcomes
                                 )
                             )
                            """);
                    params.put("outcomeProposalStatuses", List.of(
                            ProposalStatus.REJECTED,
                            ProposalStatus.CANCELLED,
                            ProposalStatus.NOT_INTERESTED,
                            ProposalStatus.EXPIRED
                    ));
                    params.put("allClosedOutcomes", List.of(
                            RelationshipOutcome.SUCCESSFULLY_COMPLETED,
                            RelationshipOutcome.BROKEN_CANCELLED,
                            RelationshipOutcome.WITHDRAWN_OR_CLOSED
                    ));
                }
            }
        }

        if (Boolean.TRUE.equals(filter.needsReconciliationOnly())) {
            if (filter.flaggedProposalIds() == null || filter.flaggedProposalIds().isEmpty()) {
                sb.append(" AND 1=0 ");
            } else {
                sb.append(" AND p.id IN :flaggedProposalIds ");
                params.put("flaggedProposalIds", filter.flaggedProposalIds());
            }
        }

        if (hasText(filter.search())) {
            sb.append("""
                     AND (
                         LOWER(COALESCE(p.businessId, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(fp.displayId, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(tp.displayId, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(c.businessId, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(rr.businessId, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(fp.candidateFirstName, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(tp.candidateFirstName, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(fu.phone, '')) LIKE :searchPattern
                         OR LOWER(COALESCE(tu.phone, '')) LIKE :searchPattern
                         OR LOWER(CAST(p.id AS string)) LIKE :searchPattern
                         OR EXISTS (
                             SELECT pps.id FROM ParentProfile pps
                             WHERE (pps.userAccount.id = fu.id OR pps.userAccount.id = tu.id)
                               AND LOWER(COALESCE(pps.parentName, '')) LIKE :searchPattern
                         )
                         OR EXISTS (
                             SELECT rmss.id FROM RelationshipMilestoneState rmss
                             WHERE rmss.proposal.id = p.id
                               AND (
                                   LOWER(COALESCE(rmss.businessId, '')) LIKE :searchPattern
                                   OR LOWER(COALESCE(rmss.outcomeBusinessId, '')) LIKE :searchPattern
                               )
                         )
                     )
                    """);
            params.put("searchPattern", "%" + filter.search().trim().toLowerCase() + "%");
        }

        return sb.toString();
    }

    private String resolveOrderByClause(String sort) {
        if (!hasText(sort)) {
            return "ORDER BY COALESCE(p.lastStatusAt, p.updatedAt) DESC, p.updatedAt DESC, p.id DESC";
        }

        String normalized = sort.trim().toLowerCase();
        String dir = normalized.endsWith(",asc") || normalized.endsWith(" asc") ? "ASC" : "DESC";

        if (normalized.equals("kanbanactivityat,desc")) {
            return """
                    ORDER BY greatest(p.updatedAt,
                        (SELECT max(n.createdAt) FROM RishtaPipelineNote n WHERE n.proposal.id = p.id),
                        (SELECT max(f.updatedAt) FROM CrmFollowUp f WHERE f.proposal.id = p.id
                            AND f.scheduledAt = (SELECT max(latest.scheduledAt) FROM CrmFollowUp latest
                                                 WHERE latest.proposal.id = p.id))) DESC, p.id DESC
                    """;
        }
        if (normalized.startsWith("createdat")) {
            return "ORDER BY p.createdAt " + dir + ", p.id " + dir;
        }
        if (normalized.startsWith("sentat") || normalized.startsWith("dispatchedat")) {
            return "ORDER BY p.dispatchedAt " + dir + ", p.id " + dir;
        }
        if (normalized.startsWith("matchscore")) {
            return "ORDER BY COALESCE(p.matchScore, 0) " + dir + ", p.updatedAt DESC, p.id " + dir;
        }
        if (normalized.startsWith("status")) {
            return "ORDER BY p.status " + dir + ", p.updatedAt DESC, p.id " + dir;
        }
        if (normalized.startsWith("updatedat") || normalized.startsWith("lastactivityat") || normalized.startsWith("laststatusat")) {
            return "ORDER BY COALESCE(p.lastStatusAt, p.updatedAt) " + dir + ", p.updatedAt " + dir + ", p.id " + dir;
        }

        return "ORDER BY COALESCE(p.lastStatusAt, p.updatedAt) DESC, p.updatedAt DESC, p.id DESC";
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
