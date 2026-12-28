package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationFeedbackCategory;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationRejectionReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordFeedbackRequest {

    private UUID shareAttemptId;

    @NotNull(message = "feedbackCategory is required")
    private RecommendationFeedbackCategory feedbackCategory;

    private RecommendationRejectionReason rejectionReason;

    @Size(max = 1000, message = "rejectionNotes must not exceed 1000 characters")
    private String rejectionNotes;

    @Size(max = 1000, message = "internalNotes must not exceed 1000 characters")
    private String internalNotes;

    private Integer followUpRescheduleHours;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;
}

