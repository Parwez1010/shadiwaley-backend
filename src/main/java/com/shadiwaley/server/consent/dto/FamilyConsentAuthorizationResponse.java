package com.shadiwaley.server.consent.dto;

import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.domain.ConsentEvidenceSource;
import com.shadiwaley.server.consent.domain.ConsentVerificationMode;
import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class FamilyConsentAuthorizationResponse {
    private UUID id;
    private String businessId;
    private UUID authorizingProfileId;
    private String authorizingProfileBusinessId;
    private UUID counterpartyProfileId;
    private String counterpartyProfileBusinessId;
    private String pairKey;
    private UUID recommendationId;
    private UUID proposalId;
    private UUID rishtaRequestId;
    private LifecycleActorType actorType;
    private String actorDisplayName;
    private String guardianName;
    private ParentRelation guardianRelation;
    private AuthorizedActionType authorizedAction;
    private ConsentVerificationMode verificationMode;
    private ConsentEvidenceSource evidenceSource;
    private String evidenceReference;
    private String consentScope;
    private ConsentAuthorizationStatus status;
    private Instant authorizedAt;
    private Instant withdrawnAt;
    private String withdrawnReason;
}
