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
public class ReconsiderRecommendationResponse {

    private UUID recommendationId;
    private RecommendationStatus status;
    private Instant reconsideredAt;
    private String reason;
    private RecommendationPreparationResponse preparation;
    private String message;
}

