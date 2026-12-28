package com.shadiwaley.server.crm.recommendation.dto;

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
public class PrepareRecommendationRequest {

    @NotNull(message = "customerProfileId is required")
    private UUID customerProfileId;

    @NotNull(message = "candidateProfileId is required")
    private UUID candidateProfileId;

    private UUID crmCaseId;

    @Size(max = 500, message = "customIntroduction must not exceed 500 characters")
    private String customIntroduction;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;
}

