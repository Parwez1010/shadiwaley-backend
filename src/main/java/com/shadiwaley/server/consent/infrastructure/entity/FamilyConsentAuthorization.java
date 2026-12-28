package com.shadiwaley.server.consent.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.domain.ConsentEvidenceSource;
import com.shadiwaley.server.consent.domain.ConsentVerificationMode;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "family_consent_authorization",
        indexes = {
                @Index(name = "idx_family_consent_profile_status", columnList = "authorizing_profile_id, status, authorized_at DESC"),
                @Index(name = "idx_family_consent_pair", columnList = "pair_key, authorizing_profile_id, status"),
                @Index(name = "idx_family_consent_rec", columnList = "recommendation_id"),
                @Index(name = "idx_family_consent_proposal", columnList = "proposal_id")
        }
)
public class FamilyConsentAuthorization {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "authorizing_profile_id", nullable = false)
    private UserProfile authorizingProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "authorizing_user_id", nullable = false)
    private UserAccount authorizingUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counterparty_profile_id")
    private UserProfile counterpartyProfile;

    @Column(name = "pair_key", length = 80)
    private String pairKey;

    @Column(name = "match_interest_pair_id")
    private UUID matchInterestPairId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recommendation_id")
    private CrmMatchRecommendation recommendation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id")
    private Proposal proposal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rishta_request_id")
    private RishtaRequest rishtaRequest;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 30)
    private LifecycleActorType actorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private UserAccount actorUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_employee_id")
    private EmployeeAccount actorEmployee;

    @Column(name = "actor_display_name", nullable = false, length = 150)
    private String actorDisplayName;

    @Column(name = "guardian_name", length = 150)
    private String guardianName;

    @Enumerated(EnumType.STRING)
    @Column(name = "guardian_relation", length = 40)
    private ParentRelation guardianRelation;

    @Enumerated(EnumType.STRING)
    @Column(name = "authorized_action", nullable = false, length = 50)
    private AuthorizedActionType authorizedAction;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_mode", nullable = false, length = 40)
    private ConsentVerificationMode verificationMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_source", nullable = false, length = 40)
    private ConsentEvidenceSource evidenceSource;

    @Column(name = "evidence_reference", nullable = false, length = 255)
    private String evidenceReference;

    @Column(name = "consent_scope", nullable = false, length = 80)
    private String consentScope;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ConsentAuthorizationStatus status;

    @Column(name = "authorized_at", nullable = false)
    private Instant authorizedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Column(name = "withdrawn_reason", length = 500)
    private String withdrawnReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "withdrawn_by_actor_type", length = 30)
    private LifecycleActorType withdrawnByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "withdrawn_by_user_id")
    private UserAccount withdrawnByUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "withdrawn_by_employee_id")
    private EmployeeAccount withdrawnByEmployee;

    @Column(name = "superseded_by_id")
    private UUID supersededById;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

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
        if (status == null) {
            status = ConsentAuthorizationStatus.ACTIVE;
        }
        if (authorizedAt == null) {
            authorizedAt = now;
        }
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().nextFamilyConsentId()
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.FAMILY_CONSENT);
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
