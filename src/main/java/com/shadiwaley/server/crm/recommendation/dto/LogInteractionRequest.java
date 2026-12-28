package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.domain.CrmFollowUpChannel;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationEventType;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationFeedbackCategory;
import jakarta.validation.constraints.NotBlank;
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
public class LogInteractionRequest {

    @NotNull(message = "eventType is required")
    private RecommendationEventType eventType;

    @NotBlank(message = "notes cannot be blank")
    @Size(max = 1000, message = "notes must not exceed 1000 characters")
    private String notes;

    private Integer callDurationSeconds;

    private String callOutcome;

    private RecommendationFeedbackCategory operationalOutcome; // e.g. NO_RESPONSE

    private Integer scheduleFollowUpHours;

    private CrmFollowUpChannel followUpChannel;

    private UUID followUpIdToComplete;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;
}

