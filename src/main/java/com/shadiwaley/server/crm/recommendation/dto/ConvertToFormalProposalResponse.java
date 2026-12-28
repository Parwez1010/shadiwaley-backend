package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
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
public class ConvertToFormalProposalResponse {

    private UUID recommendationId;
    private String recommendationBusinessId;
    private UUID formalProposalId;
    private String formalProposalBusinessId;
    private UUID formalRishtaRequestId;
    private String formalRishtaRequestBusinessId;
    private RecommendationStatus recommendationStatus;
    private ProposalStatus proposalStatus;
    private RishtaRequestStatus rishtaRequestStatus;
    private Instant convertedAt;
    private String actorName;
    private boolean idempotentReplay;
    private String message;
}

