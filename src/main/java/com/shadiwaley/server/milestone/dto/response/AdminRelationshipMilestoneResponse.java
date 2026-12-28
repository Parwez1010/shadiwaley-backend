package com.shadiwaley.server.milestone.dto.response;

import com.shadiwaley.server.milestone.domain.DiscussionState;
import com.shadiwaley.server.milestone.domain.EngagementState;
import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.NikahVerificationStatus;
import com.shadiwaley.server.milestone.domain.OverallRelationshipStage;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class AdminRelationshipMilestoneResponse {

    private UUID proposalId;
    private String proposalBusinessId;
    private String milestoneStateBusinessId;
    private Long stateVersion;

    private ProposalStatus proposalStatus;
    private String sourceType;

    private UUID fromProfileId;
    private String fromProfileBusinessId;
    private String fromCandidateName;
    private UUID toProfileId;
    private String toProfileBusinessId;
    private String toCandidateName;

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
    private AdminRelationshipMeetingResponse activeMeeting;
    private List<AdminRelationshipMeetingResponse> meetings;

    private EngagementState engagementState;
    private Instant engagementProposedDate;
    private Instant engagementFixedDate;
    private Instant engagementCompletedAt;
    private String engagementTimezone;
    private LifecycleActorType engagementProposedByActorType;
    private boolean engagementFromConfirmed;
    private Instant engagementFromConfirmedAt;
    private LifecycleActorType engagementFromActorType;
    private String engagementFromAuthorizationBusinessId;
    private boolean engagementToConfirmed;
    private Instant engagementToConfirmedAt;
    private LifecycleActorType engagementToActorType;
    private String engagementToAuthorizationBusinessId;
    private String engagementNotes;
    private String engagementCrmNotes;
    private String engagementCancelReason;

    // Phase 4: Nikah & Verification
    private NikahState nikahState;
    private Instant nikahProposedDate;
    private Instant nikahFixedDate;
    private Instant nikahCeremonyCompletedAt;
    private String nikahTimezone;
    private String nikahVenueOrInstructions;
    private LifecycleActorType nikahProposedByActorType;
    private boolean nikahFromConfirmed;
    private Instant nikahFromConfirmedAt;
    private LifecycleActorType nikahFromActorType;
    private String nikahFromAuthorizationBusinessId;
    private boolean nikahToConfirmed;
    private Instant nikahToConfirmedAt;
    private LifecycleActorType nikahToActorType;
    private String nikahToAuthorizationBusinessId;
    private String nikahNotes;
    private String nikahCrmNotes;
    private String nikahCancelReason;

    private Instant nikahCompletionReportedAt;
    private String nikahCompletionReportedBySide;
    private LifecycleActorType nikahCompletionReportedByActor;
    private boolean nikahCompletionFromConfirmed;
    private boolean nikahCompletionToConfirmed;
    private String nikahCompletionReportSource;
    private String nikahCompletionReportRef;

    private NikahVerificationStatus nikahVerificationStatus;
    private Instant nikahVerifiedAt;
    private String nikahVerifiedByEmployeeName;
    private String nikahVerificationMethod;
    private String nikahVerificationReference;
    private String nikahVerificationNotes;
    private String verificationPolicyNote;

    // Phase 4: Final Relationship Outcome & Closure
    private RelationshipOutcome relationshipOutcome;
    private String outcomeBusinessId;
    private String outcomeReason;
    private String outcomeCrmNotes;
    private Instant outcomeClosedAt;
    private LifecycleActorType outcomeClosedByActorType;
    private boolean crmCaseClosedOnOutcome;
    private String crmCaseStatus;
    private String crmCaseStage;

    private boolean consentWithdrawn;
    private boolean blocked;
    private String blockedReason;
    private List<String> allowedAdminActions;

    private List<AdminRelationshipMilestoneEventResponse> timeline;
}
