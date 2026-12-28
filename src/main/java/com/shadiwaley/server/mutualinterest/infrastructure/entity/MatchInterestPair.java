package com.shadiwaley.server.mutualinterest.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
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
        name = "match_interest_pair",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_match_interest_pair_key", columnNames = "pair_key")
        },
        indexes = {
                @Index(name = "idx_match_interest_pair_a", columnList = "profile_a_id, mutual_state"),
                @Index(name = "idx_match_interest_pair_b", columnList = "profile_b_id, mutual_state"),
                @Index(name = "idx_match_interest_pair_proposal", columnList = "formal_proposal_id"),
                @Index(name = "idx_match_interest_pair_rishta", columnList = "formal_rishta_request_id")
        }
)
public class MatchInterestPair {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @Column(name = "pair_key", length = 80, nullable = false, updatable = false)
    private String pairKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_a_id", nullable = false)
    private UserProfile profileA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_b_id", nullable = false)
    private UserProfile profileB;

    @Enumerated(EnumType.STRING)
    @Column(name = "side_a_decision", nullable = false, length = 30)
    private SideInterestDecision sideADecision;

    @Column(name = "side_a_decided_at")
    private Instant sideADecidedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "side_a_actor_type", length = 30)
    private LifecycleActorType sideAActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "side_a_authorization_id")
    private FamilyConsentAuthorization sideAAuthorization;

    @Enumerated(EnumType.STRING)
    @Column(name = "side_b_decision", nullable = false, length = 30)
    private SideInterestDecision sideBDecision;

    @Column(name = "side_b_decided_at")
    private Instant sideBDecidedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "side_b_actor_type", length = 30)
    private LifecycleActorType sideBActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "side_b_authorization_id")
    private FamilyConsentAuthorization sideBAuthorization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rec_a_to_b_id")
    private CrmMatchRecommendation recAToB;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rec_b_to_a_id")
    private CrmMatchRecommendation recBToA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "formal_proposal_id")
    private Proposal formalProposal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "formal_rishta_request_id")
    private RishtaRequest formalRishtaRequest;

    @Enumerated(EnumType.STRING)
    @Column(name = "mutual_state", nullable = false, length = 50)
    private MutualInterestState mutualState;

    @Column(name = "last_state_reason", length = 255)
    private String lastStateReason;

    @Column(name = "last_evaluated_at", nullable = false)
    private Instant lastEvaluatedAt;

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
        if (sideADecision == null) {
            sideADecision = SideInterestDecision.NO_RESPONSE;
        }
        if (sideBDecision == null) {
            sideBDecision = SideInterestDecision.NO_RESPONSE;
        }
        if (mutualState == null) {
            mutualState = MutualInterestState.NO_INTEREST;
        }
        if (lastEvaluatedAt == null) {
            lastEvaluatedAt = now;
        }
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().nextMutualInterestId()
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.MUTUAL_INTEREST);
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
