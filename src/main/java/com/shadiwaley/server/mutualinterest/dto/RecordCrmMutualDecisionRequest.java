package com.shadiwaley.server.mutualinterest.dto;

import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.parent.domain.ParentRelation;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
public class RecordCrmMutualDecisionRequest {
    private UUID authorizingProfileId;
    private UUID candidateProfileId;
    private UUID crmCaseId;
    private UUID recommendationId;
    private SideInterestDecision decision;
    private boolean waliAuthorizationConfirmed;
    private String guardianName;
    private ParentRelation guardianRelation;
    private String authorizationSource;
    private String evidenceReference;
    private String consentScope;
    private Instant authorizedAt;
    private String reason;
    private String idempotencyKey;
}
