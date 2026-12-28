package com.shadiwaley.server.proposal.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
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
@Table(name = "proposal")
public class Proposal {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_profile_id", nullable = false)
    private UserProfile fromProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_profile_id", nullable = false)
    private UserProfile toProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crm_case_id")
    private CrmCase crmCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rishta_request_id")
    private RishtaRequest rishtaRequest;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ProposalStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "dispatch_channel", nullable = false, length = 50)
    private ProposalDispatchChannel dispatchChannel;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Column(name = "match_score")
    private Integer matchScore;

    @Column(name = "share_profile_photo", nullable = false)
    private boolean shareProfilePhoto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatched_by_employee_id")
    private EmployeeAccount dispatchedByEmployee;

    @Column(name = "dispatched_by_name", length = 150)
    private String dispatchedByName;

    @Column(name = "dispatched_at", nullable = false)
    private Instant dispatchedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_updated_by_employee_id")
    private EmployeeAccount lastUpdatedByEmployee;

    @Column(name = "last_updated_by_name", length = 150)
    private String lastUpdatedByName;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_updated_by_actor_type", length = 30)
    private LifecycleActorType lastUpdatedByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_updated_by_user_id")
    private UserAccount lastUpdatedByUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", length = 50)
    private ProposalSourceType sourceType;

    @Column(name = "viewed_at")
    private Instant viewedAt;

    @Column(name = "last_status_at")
    private Instant lastStatusAt;

    @Column(name = "closed_reason", columnDefinition = "TEXT")
    private String closedReason;

    @Column(name = "paused", nullable = false)
    private boolean paused = false;

    @Column(name = "paused_reason", length = 500)
    private String pausedReason;

    @Column(name = "paused_at")
    private Instant pausedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "paused_by_proposal_id")
    private Proposal pausedByProposal;

    @Column(name = "last_updated_at")
    private Instant lastUpdatedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();

        if (id == null) id = UUID.randomUUID();
        if (status == null) status = ProposalStatus.SENT;
        if (dispatchedAt == null) dispatchedAt = now;
        if (lastStatusAt == null) lastStatusAt = now;
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().nextProposalId()
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.PROPOSAL);
        }

        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}