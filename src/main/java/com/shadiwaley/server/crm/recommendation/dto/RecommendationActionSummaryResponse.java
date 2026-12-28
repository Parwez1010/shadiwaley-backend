package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationFeedbackCategory;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationRejectionReason;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecommendationActionSummaryResponse {

    private UUID recommendationId;
    private UUID customerProfileId;
    private UUID candidateProfileId;
    private String candidateDisplayId;
    private RecommendationStatus currentStatus;
    private int shareCount;
    private boolean readyForFormalRequest;
    private boolean canReshare;
    private String reshareBlockReason;
    private Instant lastSharedAt;
    private Instant lastFeedbackAt;
    private RecommendationFeedbackCategory lastFeedbackCategory;
    private RecommendationRejectionReason lastRejectionReason;
    private String lastRejectionNotes;
    private List<PendingFollowUpSummary> pendingFollowUps;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PendingFollowUpSummary {
        private UUID followUpId;
        private String taskType;
        private String description;
        private Instant scheduledAt;
        private String assignedStaff;
    }
}

