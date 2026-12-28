package com.shadiwaley.server.crm.recommendation.dto;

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
public class ConfirmManualSendResponse {

    private UUID recommendationId;
    private UUID shareAttemptId;
    private RecommendationStatus status;
    private int shareCount;
    private Instant firstSharedAt;
    private Instant lastSharedAt;
    private Instant followUpScheduledAt;
    private UUID followUpId;
    private Instant confirmedAt;
    private String internalNotes;
}

