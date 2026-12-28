package com.shadiwaley.server.mutualinterest.dto;

import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.domain.ConsentVerificationMode;
import com.shadiwaley.server.consent.dto.FamilyConsentAuthorizationResponse;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class MutualInterestPairResponse {
    private UUID pairId;
    private String pairBusinessId;
    private String pairKey;
    private Long version;

    // Canonical Side A & Side B (plus caller perspective convenience)
    private UUID profileAId;
    private String profileABusinessId;
    private String profileAName;
    private String profileASide;
    private SideInterestDecision sideADecision;
    private Instant sideADecidedAt;
    private LifecycleActorType sideAActorType;
    private boolean sideAParentProfileComplete;
    private boolean sideAAuthorized;
    private ConsentAuthorizationStatus sideAAuthorizationStatus;
    private ConsentVerificationMode sideAVerificationMode;
    private String sideAGuardianName;

    private UUID profileBId;
    private String profileBBusinessId;
    private String profileBName;
    private String profileBSide;
    private SideInterestDecision sideBDecision;
    private Instant sideBDecidedAt;
    private LifecycleActorType sideBActorType;
    private boolean sideBParentProfileComplete;
    private boolean sideBAuthorized;
    private ConsentAuthorizationStatus sideBAuthorizationStatus;
    private ConsentVerificationMode sideBVerificationMode;
    private String sideBGuardianName;

    private MutualInterestState mutualState;
    private String mutualStateLabel;
    private String stateReason;
    private Instant lastEvaluatedAt;

    private UUID recAToBId;
    private String recAToBBusinessId;
    private UUID recBToAId;
    private String recBToABusinessId;

    private UUID formalProposalId;
    private String formalProposalBusinessId;
    private ProposalStatus formalProposalStatus;
    private UUID formalRishtaRequestId;
    private String formalRishtaRequestBusinessId;
    private RishtaRequestStatus formalRishtaRequestStatus;

    private boolean eligibleForFormalConversion;
    private boolean blocked;
    private String nextPermittedAction;
    private String blockReason;
    private List<String> missingAuthorizations;
    private List<FamilyConsentAuthorizationResponse> consentLedger;
}
