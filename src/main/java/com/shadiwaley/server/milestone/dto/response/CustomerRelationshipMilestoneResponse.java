package com.shadiwaley.server.milestone.dto.response;

import com.shadiwaley.server.milestone.domain.DiscussionState;
import com.shadiwaley.server.milestone.domain.EngagementState;
import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.NikahVerificationStatus;
import com.shadiwaley.server.milestone.domain.OverallRelationshipStage;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class CustomerRelationshipMilestoneResponse {

    private UUID proposalId;
    private String proposalBusinessId;
    private String milestoneStateBusinessId;
    private Long stateVersion;

    private String viewerFamilySide;
    private String sourceChannel;

    private OverallRelationshipStage overallStage;
    private String overallStageLabel;
    private String nextRequiredAction;
    private String nextRequiredFamilySide;
    private boolean engagementAllowed;
    private boolean nikahAllowed;

    private DiscussionState discussionState;
    private Instant discussionStartedAt;
    private Instant discussionUpdatedAt;

    private String meetingState;
    private CustomerRelationshipMeetingResponse activeMeeting;
    private List<CustomerRelationshipMeetingResponse> meetings;

    private EngagementState engagementState;
    private Instant engagementProposedDate;
    private Instant engagementFixedDate;
    private Instant engagementCompletedAt;
    private String engagementTimezone;
    private boolean yourEngagementConfirmed;
    private Instant yourEngagementConfirmedAt;
    private boolean partnerEngagementConfirmed;
    private Instant partnerEngagementConfirmedAt;
    private String engagementNotes;
    private String engagementCancelReason;

    // Phase 4: Customer-safe Nikah & Final Outcome
    private NikahState nikahState;
    private Instant nikahProposedDate;
    private Instant nikahFixedDate;
    private Instant nikahCeremonyCompletedAt;
    private String nikahTimezone;
    private String nikahVenueOrInstructions;
    private boolean yourNikahConfirmed;
    private Instant yourNikahConfirmedAt;
    private boolean partnerNikahConfirmed;
    private Instant partnerNikahConfirmedAt;
    private String nikahNotes;
    private String nikahCancelReason;

    private boolean yourCompletionConfirmed;
    private boolean partnerCompletionConfirmed;
    private NikahVerificationStatus nikahVerificationStatus;
    private String verificationDisclaimer;

    private RelationshipOutcome relationshipOutcome;
    private String outcomeBusinessId;
    private String outcomeReason;
    private Instant outcomeClosedAt;

    private boolean consentWithdrawn;
    private boolean blocked;
    private String blockedReason;
    private List<String> allowedCustomerActions;

    private List<CustomerRelationshipMilestoneEventResponse> timeline;
}
