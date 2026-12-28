package com.shadiwaley.server.crm.recommendation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReconsiderRecommendationRequest {

    @NotBlank(message = "reconsiderationReason is required")
    @Size(max = 500, message = "reconsiderationReason must not exceed 500 characters")
    private String reconsiderationReason;

    @Size(max = 500, message = "customIntroduction must not exceed 500 characters")
    private String customIntroduction;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;
}

