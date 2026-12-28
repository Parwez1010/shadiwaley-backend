package com.shadiwaley.server.crm.recommendation.dto;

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
public class RecordFeedbackResponse {

    private UUID recommendationId;
    private RecommendationStatus status;
    private RecommendationFeedbackCategory feedbackCategory;
    private Instant lastFeedbackAt;
    private RecommendationRejectionReason lastRejectionReason;
    private String lastRejectionNotes;
    private boolean readyForFormalRequest;
    private Instant nextFollowUpAt;
    private String message;
}

