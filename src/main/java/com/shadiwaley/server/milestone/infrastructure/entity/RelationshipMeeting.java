package com.shadiwaley.server.milestone.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.milestone.domain.MeetingOutcome;
import com.shadiwaley.server.milestone.domain.MeetingStatus;
import com.shadiwaley.server.milestone.domain.MeetingType;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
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
        name = "relationship_meeting",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_relationship_meeting_proposal_round", columnNames = {"proposal_id", "round_number"})
        },
        indexes = {
                @Index(name = "idx_relationship_meeting_proposal_status", columnList = "proposal_id, status, created_at"),
                @Index(name = "idx_relationship_meeting_scheduled", columnList = "scheduled_at")
        }
)
public class RelationshipMeeting {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id", nullable = false, updatable = false)
    private Proposal proposal;

    @Column(name = "round_number", nullable = false)
    private Integer roundNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "meeting_type", nullable = false, length = 40)
    private MeetingType meetingType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private MeetingStatus status;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone;

    @Column(name = "location_or_instructions", length = 500)
    private String locationOrInstructions;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_by_actor_type", nullable = false, length = 30)
    private LifecycleActorType proposedByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposed_by_user_id")
    private UserAccount proposedByUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposed_by_employee_id")
    private EmployeeAccount proposedByEmployee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposed_by_profile_id")
    private UserProfile proposedByProfile;

    @Column(name = "from_confirmed", nullable = false)
    private boolean fromConfirmed;

    @Column(name = "from_confirmed_at")
    private Instant fromConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_confirmed_actor_type", length = 30)
    private LifecycleActorType fromConfirmedActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_authorization_id")
    private FamilyConsentAuthorization fromAuthorization;

    @Column(name = "to_confirmed", nullable = false)
    private boolean toConfirmed;

    @Column(name = "to_confirmed_at")
    private Instant toConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_confirmed_actor_type", length = 30)
    private LifecycleActorType toConfirmedActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_authorization_id")
    private FamilyConsentAuthorization toAuthorization;

    @Column(name = "customer_summary_notes", length = 1000)
    private String customerSummaryNotes;

    @Column(name = "crm_coordination_notes", columnDefinition = "TEXT")
    private String crmCoordinationNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", length = 40)
    private MeetingOutcome outcome;

    @Column(name = "outcome_notes", length = 1000)
    private String outcomeNotes;

    @Column(name = "rescheduled_from_meeting_id")
    private UUID rescheduledFromMeetingId;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (roundNumber == null) {
            roundNumber = 1;
        }
        if (timezone == null || timezone.isBlank()) {
            timezone = "Asia/Kolkata";
        }
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().generate(BusinessIdGeneratorService.EntityPrefix.MEETING)
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.MEETING);
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
