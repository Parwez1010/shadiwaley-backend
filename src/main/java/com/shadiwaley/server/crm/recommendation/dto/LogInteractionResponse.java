package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationEventType;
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
public class LogInteractionResponse {

    private UUID eventId;
    private UUID recommendationId;
    private RecommendationEventType eventType;
    private RecommendationStatus currentStatus;
    private Instant recordedAt;
    private String actorName;
    private String notes;
    private Instant scheduledFollowUpAt;
    private UUID scheduledFollowUpId;
    private String message;
}

