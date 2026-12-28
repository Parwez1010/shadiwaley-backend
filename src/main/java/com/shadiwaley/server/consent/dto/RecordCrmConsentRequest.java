package com.shadiwaley.server.consent.dto;

import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.parent.domain.ParentRelation;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
public class RecordCrmConsentRequest {
    private UUID authorizingProfileId;
    private UUID counterpartyProfileId;
    private UUID crmCaseId;
    private UUID recommendationId;
    private UUID proposalId;
    private boolean waliAuthorizationConfirmed;
    private String guardianName;
    private ParentRelation guardianRelation;
    private String authorizationSource;
    private String evidenceReference;
    private String consentScope;
    private AuthorizedActionType authorizedAction;
    private Instant authorizedAt;
    private String idempotencyKey;
}
