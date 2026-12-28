package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConvertToFormalProposalRequest {

    @NotNull(message = "waliAuthorizationConfirmed is required")
    private Boolean waliAuthorizationConfirmed;

    @Size(max = 150, message = "guardianName must not exceed 150 characters")
    private String guardianName;

    private ParentRelation guardianRelation;

    @Size(max = 60, message = "authorizationSource must not exceed 60 characters")
    private String authorizationSource;

    @Size(max = 255, message = "evidenceReference must not exceed 255 characters")
    private String evidenceReference;

    @Size(max = 100, message = "consentScope must not exceed 100 characters")
    private String consentScope;

    private Instant authorizationTimestamp;

    @Size(max = 1000, message = "formalNote must not exceed 1000 characters")
    private String formalNote;

    private boolean shareProfilePhoto;

    private ProposalDispatchChannel dispatchChannel;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;
}

