package com.shadiwaley.server.crm.recommendation.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationRejectionReason;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "crm_match_recommendation",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_crm_rec_customer_candidate",
                        columnNames = {"customer_profile_id", "candidate_profile_id"}
                )
        },
        indexes = {
                @Index(name = "idx_crm_rec_customer_profile", columnList = "customer_profile_id"),
                @Index(name = "idx_crm_rec_candidate_profile", columnList = "candidate_profile_id"),
                @Index(name = "idx_crm_rec_case", columnList = "crm_case_id"),
                @Index(name = "idx_crm_rec_status", columnList = "current_status"),
                @Index(name = "idx_crm_rec_activity", columnList = "latest_activity_at DESC"),
                @Index(name = "idx_crm_rec_assigned_employee", columnList = "assigned_employee_id")
        }
)
public class CrmMatchRecommendation {

    @Id
    private UUID id;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_profile_id", nullable = false)
    private UserProfile customerProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_profile_id", nullable = false)
    private UserProfile candidateProfile;

    @Column(name = "pair_key", length = 80, nullable = false)
    private String pairKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crm_case_id")
    private CrmCase crmCase;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_status", nullable = false, length = 50)
    private RecommendationStatus currentStatus;

    @Column(name = "share_count", nullable = false)
    private int shareCount;

    @Column(name = "first_shared_at")
    private Instant firstSharedAt;

    @Column(name = "last_shared_at")
    private Instant lastSharedAt;

    @Column(name = "last_feedback_at")
    private Instant lastFeedbackAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_rejection_reason", length = 100)
    private RecommendationRejectionReason lastRejectionReason;

    @Column(name = "last_rejection_notes", columnDefinition = "TEXT")
    private String lastRejectionNotes;

    @Column(name = "latest_activity_at", nullable = false)
    private Instant latestActivityAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_employee_id")
    private EmployeeAccount assignedEmployee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "formal_proposal_id")
    private Proposal formalProposal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "formal_rishta_request_id")
    private RishtaRequest formalRishtaRequest;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (currentStatus == null) {
            currentStatus = RecommendationStatus.PREPARED;
        }
        if (latestActivityAt == null) {
            latestActivityAt = now;
        }
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().nextRecommendationId()
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.MATCH_RECOMMENDATION);
        }
        if (pairKey == null || pairKey.isBlank()) {
            if (customerProfile != null && candidateProfile != null
                    && customerProfile.getId() != null && candidateProfile.getId() != null) {
                pairKey = CanonicalPairKey.pairKey(customerProfile.getId(), candidateProfile.getId());
            }
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        if ((pairKey == null || pairKey.isBlank())
                && customerProfile != null && candidateProfile != null
                && customerProfile.getId() != null && candidateProfile.getId() != null) {
            pairKey = CanonicalPairKey.pairKey(customerProfile.getId(), candidateProfile.getId());
        }
        updatedAt = Instant.now();
    }
}

