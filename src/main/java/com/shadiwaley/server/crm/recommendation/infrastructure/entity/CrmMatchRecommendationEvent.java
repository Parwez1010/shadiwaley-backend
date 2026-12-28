package com.shadiwaley.server.crm.recommendation.infrastructure.entity;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationEventType;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationFeedbackCategory;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationRejectionReason;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "crm_match_recommendation_event",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_crm_rec_event_idempotency",
                        columnNames = {"recommendation_id", "idempotency_key"}
                )
        },
        indexes = {
                @Index(name = "idx_crm_rec_event_rec", columnList = "recommendation_id, event_timestamp DESC"),
                @Index(name = "idx_crm_rec_event_attempt", columnList = "share_attempt_id"),
                @Index(name = "idx_crm_rec_event_actor", columnList = "actor_employee_id"),
                @Index(name = "idx_crm_rec_event_type", columnList = "event_type")
        }
)
public class CrmMatchRecommendationEvent {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recommendation_id", nullable = false)
    private CrmMatchRecommendation recommendation;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 60)
    private RecommendationEventType eventType;

    @Column(name = "share_attempt_id")
    private UUID shareAttemptId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_employee_id")
    private EmployeeAccount actorEmployee;

    @Column(name = "actor_name", length = 150)
    private String actorName;

    @Column(name = "event_timestamp", nullable = false)
    private Instant eventTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 50)
    private RecommendationStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", length = 50)
    private RecommendationStatus newStatus;

    @Column(name = "message_snapshot", columnDefinition = "TEXT")
    private String messageSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "feedback_category", length = 50)
    private RecommendationFeedbackCategory feedbackCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "structured_rejection_reason", length = 100)
    private RecommendationRejectionReason structuredRejectionReason;

    @Column(name = "internal_notes", columnDefinition = "TEXT")
    private String internalNotes;

    @Column(name = "metadata_json", columnDefinition = "TEXT")
    private String metadataJson;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (eventTimestamp == null) {
            eventTimestamp = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
    }
}
