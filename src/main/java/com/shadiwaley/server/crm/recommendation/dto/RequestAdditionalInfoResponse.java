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
public class RequestAdditionalInfoResponse {

    private UUID recommendationId;
    private UUID candidateProfileId;
    private RecommendationStatus status;
    private String requestedInformation;
    private UUID followUpTaskId;
    private Instant requestedAt;
    private String message;
}

