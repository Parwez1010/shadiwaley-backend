package com.shadiwaley.server.mutualinterest.dto;

import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.domain.ConsentVerificationMode;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Strictly customer-safe Parda projection of bilateral pair state.
 * Never leaks CRM internal notes, employee names, private evidence references, or counterparty contact phones pre-acceptance.
 */
@Getter
@Builder
public class CustomerMutualInterestResponse {
    private UUID pairId;
    private String pairBusinessId;
    private UUID myProfileId;
    private UUID otherProfileId;
    private String otherProfileDisplayId;
    private String otherCandidateFirstName;

    private SideInterestDecision myDecision;
    private Instant myDecidedAt;
    private boolean myParentProfileComplete;
    private boolean myAuthorizationActive;
    private ConsentAuthorizationStatus myAuthorizationStatus;
    private ConsentVerificationMode myVerificationMode;

    private SideInterestDecision otherSideDecision;
    private boolean otherSideAuthorizationPending;

    private MutualInterestState mutualState;
    private String mutualStateLabel;
    private String customerStatusSummary;

    private UUID formalProposalId;
    private String formalProposalBusinessId;
    private ProposalStatus formalProposalStatus;
    private UUID formalRishtaRequestId;
    private String formalRishtaRequestBusinessId;

    private boolean canExpressInterest;
    private boolean canWithdrawInterest;
    private boolean canSendFormalRequest;
    private boolean consentWithdrawn;
    private boolean blocked;
    private String blockReason;
}
