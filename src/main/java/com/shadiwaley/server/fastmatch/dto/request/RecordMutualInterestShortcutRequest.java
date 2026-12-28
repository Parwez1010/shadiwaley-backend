package com.shadiwaley.server.fastmatch.dto.request;

import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.parent.domain.ParentRelation;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
public class RecordMutualInterestShortcutRequest {

    @NotNull(message = "authorizingProfileId is required")
    private UUID authorizingProfileId;

    @NotNull(message = "candidateProfileId is required")
    private UUID candidateProfileId;

    private UUID crmCaseId;
    private UUID recommendationId;

    @NotNull(message = "decision is required")
    private SideInterestDecision decision;

    private boolean waliAuthorizationConfirmed;
    private String guardianName;
    private ParentRelation guardianRelation;
    private String authorizationSource;
    private String evidenceReference;
    private Instant authorizedAt;
    private String reason;
}
