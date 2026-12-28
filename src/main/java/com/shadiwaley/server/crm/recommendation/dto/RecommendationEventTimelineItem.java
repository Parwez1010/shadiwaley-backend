package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationEventType;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationFeedbackCategory;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationRejectionReason;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecommendationEventTimelineItem {

    private UUID eventId;
    private RecommendationEventType eventType;
    private UUID shareAttemptId;
    private UUID actorEmployeeId;
    private String actorName;
    private Instant eventTimestamp;
    private RecommendationStatus previousStatus;
    private RecommendationStatus newStatus;
    private RecommendationFeedbackCategory feedbackCategory;
    private RecommendationRejectionReason structuredRejectionReason;
    private String internalNotes;
    private String messageSnapshot;
    private String metadataJson;
}

