package com.shadiwaley.server.crm.recommendation.dto;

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
public class RecommendationActionReadinessResponse {

    private UUID recommendationId;
    private UUID customerProfileId;
    private UUID candidateProfileId;
    private String candidateDisplayId;
    private RecommendationStatus currentStatus;
    private int shareCount;
    private boolean previouslyShared;
    private Instant lastSharedAt;
    private boolean formalWorkflowLinked;
    private UUID formalProposalId;
    private UUID formalRishtaRequestId;
    private List<RecommendationActionOption> availableActions;
}

