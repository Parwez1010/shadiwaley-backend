package com.shadiwaley.server.rishtapipeline.dto.response;

import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhase;
import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class RishtaPipelineItemResponse {

    private UUID pipelineId;
    private UUID proposalId;
    private String proposalBusinessId;
    private String businessId;

    private UUID crmCaseId;
    private String crmCaseBusinessId;

    private UUID rishtaRequestId;
    private String rishtaRequestBusinessId;

    private UUID fromProfileId;
    private String fromProfileBusinessId;
    private UUID fromUserId;

    private UUID toProfileId;
    private String toProfileBusinessId;
    private UUID toUserId;

    private UUID chatRoomId;

    private String fromCandidateName;
    private String fromParentName;
    private String fromPhone;
    private String fromSide;
    private String fromDistrict;

    private String toCandidateName;
    private String toParentName;
    private String toPhone;
    private String toSide;
    private String toDistrict;

    private Integer matchScore;

    private ProposalStatus status;
    private RishtaLifecyclePhase lifecyclePhase;
    private String lifecyclePhaseLabel;
    private boolean paused;
    private String pausedReason;
    private Instant pausedAt;
    private UUID pausedByProposalId;
    private String pausedByProposalBusinessId;

    private RishtaPipelineStage pipelineStage;
    private String pipelineStageLabel;

    private ProposalDispatchChannel dispatchChannel;
    private ProposalSourceType sourceType;

    private UUID assignedEmployeeId;
    private String assignedEmployeeName;

    private Instant sentAt;
    private Instant viewedAt;
    private Instant lastStatusAt;
    private Instant lastActivityAt;

    private Instant nextFollowUpAt;
    private boolean overdue;
    private Long ageInDays;

    private String fromPlanName;
    private String fromPaymentStatus;
    private String fromSubscriptionStatus;

    private String lastNote;

    private Instant createdAt;
    private Instant updatedAt;

    private LifecycleActorType lastUpdatedByActorType;
    private String lastUpdatedByName;
    private List<ProposalStatus> allowedNextStatuses;
    private boolean terminal;
    private boolean customerOriginated;
    private boolean unassigned;

    // Mutual Interest & Wali Authorization summary
    private UUID mutualPairId;
    private String mutualPairBusinessId;
    private String mutualState;
    private String mutualStateLabel;
    private boolean fromFamilyAuthorized;
    private boolean toFamilyAuthorized;
    private String fromVerificationMode;
    private String toVerificationMode;
    private boolean consentWithdrawn;

    // Unified Family Meetings & Engagement milestone summary
    private String overallStage;
    private String overallStageLabel;
    private String discussionState;
    private String milestoneDiscussionLabel;
    private String meetingState;
    private String engagementState;
    private Instant engagementDate;
    private String nextMilestoneAction;
    private String nextRequiredFamilySide;

    // Nikah & Final Outcome summary
    private String nikahState;
    private Instant nikahDate;
    private String nikahVerificationStatus;
    private String relationshipOutcome;
    private String outcomeBusinessId;

    // Legacy reconciliation markers
    private boolean needsReconciliation;
    private List<String> reconciliationIssues;
}