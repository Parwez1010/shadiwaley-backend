package com.shadiwaley.server.customer.proposal.dto.response;

import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class CustomerProposalItemResponse {

    private UUID requestId;
    private UUID proposalId;
    private String proposalBusinessId;
    private UUID rishtaRequestId;
    private String rishtaRequestBusinessId;
    private String sourceChannel;

    private UUID otherUserId;
    private UUID otherProfileId;
    private String otherProfileDisplayId;

    private String candidateName;
    private String parentName;
    private String phone;
    private String side;

    private Short age;
    private String district;
    private String state;
    private String caste;
    private String maslak;
    private String education;
    private String professionTitle;

    private RishtaRequestStatus status;
    private String relationshipStatus;
    private String relationshipStageLabel;
    private boolean paused;
    private String holdNotice;

    private String senderNote;

    private boolean chatEnabled;
    private UUID chatRoomId;

    private Instant expiresAt;
    private Instant createdAt;
    private Instant updatedAt;

    private boolean canAccept;
    private boolean canReject;
    private boolean canCancel;

    // Phase 2: Customer-safe mutual interest & consent/Parda status
    private String mutualState;
    private String mutualStateLabel;
    private String myConsentStatus;
    private boolean consentWithdrawn;
    private boolean blocked;

    // Phase 3: Customer-safe Unified Meetings & Engagement milestone summary
    private String overallStage;
    private String overallStageLabel;
    private String meetingState;
    private String engagementState;
    private Instant engagementDate;
    private String nextMilestoneAction;
    private String nextRequiredFamilySide;

    // Phase 4: Customer-safe Nikah & Outcome summary
    private String nikahState;
    private Instant nikahDate;
    private String nikahVerificationStatus;
    private String relationshipOutcome;
    private String outcomeBusinessId;
}