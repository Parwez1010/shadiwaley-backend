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
public class RecommendationPreparationResponse {

    private UUID recommendationId;
    private String recommendationBusinessId;
    private UUID shareAttemptId;
    private UUID customerProfileId;
    private String customerBusinessId;
    private UUID candidateProfileId;
    private String candidateDisplayId;
    private String candidateBusinessId;
    private String candidateFirstName;
    private RecommendationStatus status;
    private String preparedMessage;
    private boolean cardAvailable;
    private String cardDownloadUrl;
    private boolean photoAuthorized;
    private String photoOmissionReason;
    private Instant preparedAt;
}

