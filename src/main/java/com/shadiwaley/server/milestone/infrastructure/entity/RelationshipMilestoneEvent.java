package com.shadiwaley.server.milestone.infrastructure.entity;

import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.milestone.domain.MilestoneCategory;
import com.shadiwaley.server.milestone.domain.MilestoneEventType;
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
        name = "relationship_milestone_event",
        indexes = {
                @Index(name = "idx_milestone_event_proposal_created", columnList = "proposal_id, created_at"),
                @Index(name = "idx_milestone_event_meeting", columnList = "meeting_id")
        }
)
public class RelationshipMilestoneEvent {

    @Id
    private UUID id;

    @Column(name = "business_id", length = 32, unique = true, nullable = false, updatable = false)
    private String businessId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id", nullable = false, updatable = false)
    private Proposal proposal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "meeting_id")
    private RelationshipMeeting meeting;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private MilestoneCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 60)
    private MilestoneEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 30)
    private LifecycleActorType actorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private UserAccount actorUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_employee_id")
    private EmployeeAccount actorEmployee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_profile_id")
    private UserProfile actorProfile;

    @Column(name = "actor_display_name", nullable = false, length = 150)
    private String actorDisplayName;

    @Column(name = "previous_state", length = 60)
    private String previousState;

    @Column(name = "new_state", nullable = false, length = 60)
    private String newState;

    @Column(name = "event_date")
    private Instant eventDate;

    @Column(name = "timezone", length = 64)
    private String timezone;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "internal_crm_notes", columnDefinition = "TEXT")
    private String internalCrmNotes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consent_authorization_id")
    private FamilyConsentAuthorization consentAuthorization;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (businessId == null || businessId.isBlank()) {
            businessId = BusinessIdGeneratorService.getInstance() != null
                    ? BusinessIdGeneratorService.getInstance().generate(BusinessIdGeneratorService.EntityPrefix.MILESTONE_EVENT)
                    : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.MILESTONE_EVENT);
        }
    }
}
