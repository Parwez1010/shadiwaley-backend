package com.shadiwaley.server.milestone.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.milestone.domain.DiscussionState;
import com.shadiwaley.server.milestone.domain.EngagementState;
import com.shadiwaley.server.milestone.domain.MeetingStatus;
import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.NikahVerificationStatus;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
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
        name = "relationship_milestone_state",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_milestone_state_proposal", columnNames = "proposal_id")
        },
        indexes = {
                @Index(name = "idx_milestone_state_meeting", columnList = "meeting_state"),
                @Index(name = "idx_milestone_state_engagement", columnList = "engagement_state, engagement_fixed_date")
        }
)
public class RelationshipMilestoneState {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id", nullable = false, updatable = false)
    private Proposal proposal;

    @Enumerated(EnumType.STRING)
    @Column(name = "discussion_state", nullable = false, length = 40)
    private DiscussionState discussionState;

    @Column(name = "discussion_started_at")
    private Instant discussionStartedAt;

    @Column(name = "discussion_updated_at")
    private Instant discussionUpdatedAt;

    @Column(name = "meeting_state", nullable = false, length = 40)
    private String meetingState;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "active_meeting_id")
    private RelationshipMeeting activeMeeting;

    @Enumerated(EnumType.STRING)
    @Column(name = "engagement_state", nullable = false, length = 50)
    private EngagementState engagementState;

    @Column(name = "engagement_proposed_date")
    private Instant engagementProposedDate;

    @Column(name = "engagement_fixed_date")
    private Instant engagementFixedDate;

    @Column(name = "engagement_completed_at")
    private Instant engagementCompletedAt;

    @Column(name = "engagement_timezone", nullable = false, length = 64)
    private String engagementTimezone;

    @Enumerated(EnumType.STRING)
    @Column(name = "engagement_proposed_by_actor_type", length = 30)
    private LifecycleActorType engagementProposedByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "engagement_proposed_by_profile_id")
    private UserProfile engagementProposedByProfile;

    @Column(name = "engagement_from_confirmed", nullable = false)
    private boolean engagementFromConfirmed;

    @Column(name = "engagement_from_confirmed_at")
    private Instant engagementFromConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "engagement_from_actor_type", length = 30)
    private LifecycleActorType engagementFromActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "engagement_from_authorization_id")
    private FamilyConsentAuthorization engagementFromAuthorization;

    @Column(name = "engagement_to_confirmed", nullable = false)
    private boolean engagementToConfirmed;

    @Column(name = "engagement_to_confirmed_at")
    private Instant engagementToConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "engagement_to_actor_type", length = 30)
    private LifecycleActorType engagementToActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "engagement_to_authorization_id")
    private FamilyConsentAuthorization engagementToAuthorization;

    @Column(name = "engagement_notes", columnDefinition = "TEXT")
    private String engagementNotes;

    @Column(name = "engagement_crm_notes", columnDefinition = "TEXT")
    private String engagementCrmNotes;

    @Column(name = "engagement_cancel_reason", length = 500)
    private String engagementCancelReason;

    // -------------------------------------------------------------------------
    // Phase 4: Nikah Scheduling, Completion Reporting, Verification & Closure
    // -------------------------------------------------------------------------
    @Enumerated(EnumType.STRING)
    @Column(name = "nikah_state", nullable = false, length = 50)
    private NikahState nikahState;

    @Column(name = "nikah_proposed_date")
    private Instant nikahProposedDate;

    @Column(name = "nikah_fixed_date")
    private Instant nikahFixedDate;

    @Column(name = "nikah_timezone", nullable = false, length = 64)
    private String nikahTimezone;

    @Column(name = "nikah_venue_or_instructions", length = 500)
    private String nikahVenueOrInstructions;

    @Enumerated(EnumType.STRING)
    @Column(name = "nikah_proposed_by_actor_type", length = 30)
    private LifecycleActorType nikahProposedByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nikah_proposed_by_profile_id")
    private UserProfile nikahProposedByProfile;

    @Column(name = "nikah_from_confirmed", nullable = false)
    private boolean nikahFromConfirmed;

    @Column(name = "nikah_from_confirmed_at")
    private Instant nikahFromConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "nikah_from_actor_type", length = 30)
    private LifecycleActorType nikahFromActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nikah_from_authorization_id")
    private FamilyConsentAuthorization nikahFromAuthorization;

    @Column(name = "nikah_to_confirmed", nullable = false)
    private boolean nikahToConfirmed;

    @Column(name = "nikah_to_confirmed_at")
    private Instant nikahToConfirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "nikah_to_actor_type", length = 30)
    private LifecycleActorType nikahToActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nikah_to_authorization_id")
    private FamilyConsentAuthorization nikahToAuthorization;

    @Column(name = "nikah_notes", columnDefinition = "TEXT")
    private String nikahNotes;

    @Column(name = "nikah_crm_notes", columnDefinition = "TEXT")
    private String nikahCrmNotes;

    @Column(name = "nikah_cancel_reason", length = 500)
    private String nikahCancelReason;

    @Column(name = "nikah_completion_reported_at")
    private Instant nikahCompletionReportedAt;

    @Column(name = "nikah_ceremony_completed_at")
    private Instant nikahCeremonyCompletedAt;

    @Column(name = "nikah_completion_reported_by_side", length = 30)
    private String nikahCompletionReportedBySide;

    @Enumerated(EnumType.STRING)
    @Column(name = "nikah_completion_reported_by_actor", length = 30)
    private LifecycleActorType nikahCompletionReportedByActor;

    @Column(name = "nikah_completion_from_confirmed", nullable = false)
    private boolean nikahCompletionFromConfirmed;

    @Column(name = "nikah_completion_to_confirmed", nullable = false)
    private boolean nikahCompletionToConfirmed;

    @Column(name = "nikah_completion_report_source", length = 60)
    private String nikahCompletionReportSource;

    @Column(name = "nikah_completion_report_ref", length = 255)
    private String nikahCompletionReportRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "nikah_verification_status", nullable = false, length = 40)
    private NikahVerificationStatus nikahVerificationStatus;

    @Column(name = "nikah_verified_at")
    private Instant nikahVerifiedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nikah_verified_by_employee_id")
    private EmployeeAccount nikahVerifiedByEmployee;

    @Column(name = "nikah_verification_method", length = 60)
    private String nikahVerificationMethod;

    @Column(name = "nikah_verification_reference", length = 255)
    private String nikahVerificationReference;

    @Column(name = "nikah_verification_notes", columnDefinition = "TEXT")
    private String nikahVerificationNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship_outcome", nullable = false, length = 40)
    private RelationshipOutcome relationshipOutcome;

    @Column(name = "outcome_business_id", length = 32, unique = true)
    private String outcomeBusinessId;

    @Column(name = "outcome_reason", length = 500)
    private String outcomeReason;

    @Column(name = "outcome_crm_notes", columnDefinition = "TEXT")
    private String outcomeCrmNotes;

    @Column(name = "outcome_closed_at")
    private Instant outcomeClosedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome_closed_by_actor_type", length = 30)
    private LifecycleActorType outcomeClosedByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "outcome_closed_by_employee_id")
    private EmployeeAccount outcomeClosedByEmployee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "outcome_closed_by_user_id")
    private UserAccount outcomeClosedByUser;

    @Column(name = "crm_case_closed_on_outcome", nullable = false)
    private boolean crmCaseClosedOnOutcome;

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
        if (discussionState == null) {
            discussionState = DiscussionState.NOT_STARTED;
        }
        if (meetingState == null || meetingState.isBlank()) {
            meetingState = "NONE";
        }
        if (engagementState == null) {
            engagementState = EngagementState.NONE;
        }
        if (engagementTimezone == null || engagementTimezone.isBlank()) {
            engagementTimezone = "Asia/Kolkata";
        }
        if (nikahState == null) {
            nikahState = NikahState.NONE;
        }
        if (nikahTimezone == null || nikahTimezone.isBlank()) {
            nikahTimezone = "Asia/Kolkata";
        }
        if (nikahVerificationStatus == null) {
            nikahVerificationStatus = NikahVerificationStatus.NOT_REPORTED;
        }
        if (relationshipOutcome == null) {
            relationshipOutcome = RelationshipOutcome.ACTIVE;
        }
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().generate(BusinessIdGeneratorService.EntityPrefix.MILESTONE_STATE)
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.MILESTONE_STATE);
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }

    public static String toSummaryMeetingState(MeetingStatus status) {
        if (status == null) {
            return "NONE";
        }
        return switch (status) {
            case PROPOSED -> "MEETING_PROPOSED";
            case AWAITING_CONFIRMATION -> "MEETING_AWAITING_CONFIRMATION";
            case SCHEDULED -> "MEETING_SCHEDULED";
            case COMPLETED -> "MEETING_COMPLETED";
            case POSTPONED -> "MEETING_POSTPONED";
            case CANCELLED -> "MEETING_CANCELLED";
        };
    }
}
