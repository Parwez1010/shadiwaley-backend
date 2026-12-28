package com.shadiwaley.server.rishtapipeline.application.service;

import com.shadiwaley.server.chat.infrastructure.entity.FamilyChatRoom;
import com.shadiwaley.server.crm.infrastructure.entity.CrmFollowUp;
import com.shadiwaley.server.milestone.domain.DiscussionState;
import com.shadiwaley.server.milestone.domain.RelationshipStageResolver;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.revenue.dto.response.SubscriptionResponse;
import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import com.shadiwaley.server.rishtapipeline.dto.response.RishtaPipelineItemResponse;
import com.shadiwaley.server.rishtapipeline.infrastructure.entity.ProposalLifecyclePhaseView;
import com.shadiwaley.server.rishtapipeline.infrastructure.entity.RishtaPipelineNote;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Collections;

@Component
@RequiredArgsConstructor
public class RishtaPipelineMapper {

    private final RishtaPipelineStageResolver stageResolver;
    private final ProposalTransitionPolicy transitionPolicy;

    public RishtaPipelineItemResponse toResponse(
            Proposal proposal,
            ParentProfile fromParent,
            ParentProfile toParent,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote,
            SubscriptionResponse fromSubscription
    ) {
        return toResponse(proposal, fromParent, toParent, latestFollowUp, latestNote, fromSubscription, null, false, false, null, null, false);
    }

    public RishtaPipelineItemResponse toResponse(
            Proposal proposal,
            ParentProfile fromParent,
            ParentProfile toParent,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote,
            SubscriptionResponse fromSubscription,
            MatchInterestPair mutualPair,
            boolean fromFamilyAuthorized,
            boolean toFamilyAuthorized,
            String fromVerificationMode,
            String toVerificationMode,
            boolean consentWithdrawn
    ) {
        return toResponse(
                proposal, fromParent, toParent, latestFollowUp, latestNote, fromSubscription,
                mutualPair, fromFamilyAuthorized, toFamilyAuthorized, fromVerificationMode, toVerificationMode,
                consentWithdrawn, null, null
        );
    }

    public RishtaPipelineItemResponse toResponse(
            Proposal proposal,
            ParentProfile fromParent,
            ParentProfile toParent,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote,
            SubscriptionResponse fromSubscription,
            MatchInterestPair mutualPair,
            boolean fromFamilyAuthorized,
            boolean toFamilyAuthorized,
            String fromVerificationMode,
            String toVerificationMode,
            boolean consentWithdrawn,
            RelationshipMilestoneState milestoneState,
            RelationshipStageResolver.ResolvedStage resolvedStage
    ) {
        return toResponse(
                proposal, fromParent, toParent, latestFollowUp, latestNote, fromSubscription,
                mutualPair, fromFamilyAuthorized, toFamilyAuthorized, fromVerificationMode, toVerificationMode,
                consentWithdrawn, milestoneState, resolvedStage, null
        );
    }

    public RishtaPipelineItemResponse toResponse(
            Proposal proposal,
            ParentProfile fromParent,
            ParentProfile toParent,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote,
            SubscriptionResponse fromSubscription,
            MatchInterestPair mutualPair,
            boolean fromFamilyAuthorized,
            boolean toFamilyAuthorized,
            String fromVerificationMode,
            String toVerificationMode,
            boolean consentWithdrawn,
            RelationshipMilestoneState milestoneState,
            RelationshipStageResolver.ResolvedStage resolvedStage,
            ProposalLifecyclePhaseView phaseView
    ) {
        return toResponse(
                proposal, fromParent, toParent, latestFollowUp, latestNote, fromSubscription,
                mutualPair, fromFamilyAuthorized, toFamilyAuthorized, fromVerificationMode, toVerificationMode,
                consentWithdrawn, milestoneState, resolvedStage, phaseView, null
        );
    }

    public RishtaPipelineItemResponse toResponse(
            Proposal proposal,
            ParentProfile fromParent,
            ParentProfile toParent,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote,
            SubscriptionResponse fromSubscription,
            MatchInterestPair mutualPair,
            boolean fromFamilyAuthorized,
            boolean toFamilyAuthorized,
            String fromVerificationMode,
            String toVerificationMode,
            boolean consentWithdrawn,
            RelationshipMilestoneState milestoneState,
            RelationshipStageResolver.ResolvedStage resolvedStage,
            ProposalLifecyclePhaseView phaseView,
            FamilyChatRoom chatRoom
    ) {
        return toResponse(
                proposal, fromParent, toParent, latestFollowUp, latestNote, fromSubscription,
                mutualPair, fromFamilyAuthorized, toFamilyAuthorized, fromVerificationMode, toVerificationMode,
                consentWithdrawn, milestoneState, resolvedStage, phaseView, chatRoom, List.of()
        );
    }

    public RishtaPipelineItemResponse toResponse(
            Proposal proposal,
            ParentProfile fromParent,
            ParentProfile toParent,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote,
            SubscriptionResponse fromSubscription,
            MatchInterestPair mutualPair,
            boolean fromFamilyAuthorized,
            boolean toFamilyAuthorized,
            String fromVerificationMode,
            String toVerificationMode,
            boolean consentWithdrawn,
            RelationshipMilestoneState milestoneState,
            RelationshipStageResolver.ResolvedStage resolvedStage,
            ProposalLifecyclePhaseView phaseView,
            FamilyChatRoom chatRoom,
            List<String> reconciliationIssues
    ) {

        RishtaPipelineStage stage =
                stageResolver.resolve(proposal.getStatus());

        Instant lastActivityAt = resolveLastActivityAt(
                proposal,
                latestFollowUp,
                latestNote
        );

        boolean overdue =
                latestFollowUp != null
                        && latestFollowUp.getScheduledAt() != null
                        && latestFollowUp.getScheduledAt().isBefore(Instant.now())
                        && (
                        latestFollowUp.getStatus() == null
                                || !"COMPLETED".equalsIgnoreCase(latestFollowUp.getStatus().name())
                );

        long ageInDays = Duration.between(
                proposal.getCreatedAt(),
                Instant.now()
        ).toDays();

        return RishtaPipelineItemResponse.builder()
                .pipelineId(proposal.getId())
                .proposalId(proposal.getId())
                .proposalBusinessId(proposal.getBusinessId())
                .businessId(proposal.getBusinessId())
                .lifecyclePhase(phaseView != null ? phaseView.getLifecyclePhase() : null)
                .lifecyclePhaseLabel(phaseView != null && phaseView.getLifecyclePhase() != null
                        ? phaseView.getLifecyclePhase().label()
                        : null)
                .paused(phaseView != null ? phaseView.isPaused() : proposal.isPaused())
                .pausedReason(proposal.getPausedReason())
                .pausedAt(proposal.getPausedAt())
                .pausedByProposalId(proposal.getPausedByProposal() != null ? proposal.getPausedByProposal().getId() : null)
                .pausedByProposalBusinessId(proposal.getPausedByProposal() != null ? proposal.getPausedByProposal().getBusinessId() : null)

                .crmCaseId(
                        proposal.getCrmCase() != null
                                ? proposal.getCrmCase().getId()
                                : null
                )
                .crmCaseBusinessId(
                        proposal.getCrmCase() != null
                                ? proposal.getCrmCase().getBusinessId()
                                : null
                )

                .rishtaRequestId(
                        proposal.getRishtaRequest() != null
                                ? proposal.getRishtaRequest().getId()
                                : null
                )
                .rishtaRequestBusinessId(
                        proposal.getRishtaRequest() != null
                                ? proposal.getRishtaRequest().getBusinessId()
                                : null
                )

                .fromProfileId(
                        proposal.getFromProfile() != null
                                ? proposal.getFromProfile().getId()
                                : null
                )
                .fromProfileBusinessId(
                        proposal.getFromProfile() != null
                                ? proposal.getFromProfile().getDisplayId()
                                : null
                )
                .fromUserId(
                        proposal.getFromProfile() != null && proposal.getFromProfile().getUserAccount() != null
                                ? proposal.getFromProfile().getUserAccount().getId()
                                : null
                )

                .toProfileId(
                        proposal.getToProfile() != null
                                ? proposal.getToProfile().getId()
                                : null
                )
                .toProfileBusinessId(
                        proposal.getToProfile() != null
                                ? proposal.getToProfile().getDisplayId()
                                : null
                )
                .toUserId(
                        proposal.getToProfile() != null && proposal.getToProfile().getUserAccount() != null
                                ? proposal.getToProfile().getUserAccount().getId()
                                : null
                )
                .chatRoomId(chatRoom != null ? chatRoom.getId() : null)

                .fromCandidateName(
                        proposal.getFromProfile() != null
                                ? proposal.getFromProfile().getCandidateFirstName()
                                : null
                )

                .fromParentName(
                        fromParent != null
                                ? fromParent.getParentName()
                                : null
                )

                .fromPhone(
                        proposal.getFromProfile() != null
                                && proposal.getFromProfile().getUserAccount() != null
                                ? proposal.getFromProfile().getUserAccount().getPhone()
                                : null
                )

                .fromSide(
                        proposal.getFromProfile() != null
                                && proposal.getFromProfile().getUserAccount() != null
                                ? proposal.getFromProfile().getUserAccount().getSide().name()
                                : null
                )
                .fromDistrict(
                        fromParent != null
                                ? fromParent.getDistrict()
                                : null
                )

                .toCandidateName(
                        proposal.getToProfile() != null
                                ? proposal.getToProfile().getCandidateFirstName()
                                : null
                )

                .toParentName(
                        toParent != null
                                ? toParent.getParentName()
                                : null
                )

                .toPhone(
                        proposal.getToProfile() != null
                                && proposal.getToProfile().getUserAccount() != null
                                ? proposal.getToProfile().getUserAccount().getPhone()
                                : null
                )

                .toSide(
                        proposal.getToProfile() != null
                                && proposal.getToProfile().getUserAccount() != null
                                ? proposal.getToProfile().getUserAccount().getSide().name()
                                : null
                )

                .toDistrict(
                        toParent != null
                                ? toParent.getDistrict()
                                : null
                )

                .matchScore(proposal.getMatchScore())

                .status(proposal.getStatus())

                .pipelineStage(stage)
                .pipelineStageLabel(stageResolver.label(stage))

                .dispatchChannel(proposal.getDispatchChannel())
                .sourceType(proposal.getSourceType())

                .assignedEmployeeId(
                        proposal.getCrmCase() != null
                                && proposal.getCrmCase().getAssignedEmployee() != null
                                ? proposal.getCrmCase().getAssignedEmployee().getId()
                                : null
                )

                .assignedEmployeeName(
                        proposal.getCrmCase() != null
                                && proposal.getCrmCase().getAssignedEmployee() != null
                                ? proposal.getCrmCase().getAssignedEmployee().getFullName()
                                : null
                )

                .sentAt(proposal.getDispatchedAt())
                .viewedAt(proposal.getViewedAt())
                .lastStatusAt(
                        proposal.getLastStatusAt() != null
                                ? proposal.getLastStatusAt()
                                : proposal.getUpdatedAt()
                )
                .lastActivityAt(lastActivityAt)

                .nextFollowUpAt(
                        latestFollowUp != null
                                ? latestFollowUp.getScheduledAt()
                                : null
                )

                .overdue(overdue)

                .ageInDays(ageInDays)

                .fromPlanName(
                        fromSubscription != null
                                ? fromSubscription.getPlanName()
                                : null
                )

                .fromPaymentStatus(
                        fromSubscription != null
                                && fromSubscription.getPaymentStatus() != null
                                ? fromSubscription.getPaymentStatus().name()
                                : null
                )

                .fromSubscriptionStatus(
                        fromSubscription != null
                                && fromSubscription.getSubscriptionStatus() != null
                                ? fromSubscription.getSubscriptionStatus().name()
                                : null
                )

                .lastNote(
                        latestNote != null
                                ? latestNote.getNote()
                                : null
                )

                .createdAt(proposal.getCreatedAt())
                .updatedAt(proposal.getUpdatedAt())

                .lastUpdatedByActorType(proposal.getLastUpdatedByActorType())
                .lastUpdatedByName(proposal.getLastUpdatedByName())
                .allowedNextStatuses(proposal.isPaused()
                        ? (transitionPolicy.isTerminal(proposal.getStatus()) ? List.of() : List.of(ProposalStatus.CANCELLED))
                        : transitionPolicy.allowedTargets(proposal.getStatus()))
                .terminal(transitionPolicy.isTerminal(proposal.getStatus()))
                .customerOriginated(
                        proposal.getSourceType() == ProposalSourceType.CUSTOMER_RISHTA
                                || proposal.getRishtaRequest() != null
                )
                .unassigned(
                        proposal.getCrmCase() == null
                                || proposal.getCrmCase().getAssignedEmployee() == null
                )
                .mutualPairId(mutualPair != null ? mutualPair.getId() : null)
                .mutualPairBusinessId(mutualPair != null ? mutualPair.getBusinessId() : null)
                .mutualState(mutualPair != null && mutualPair.getMutualState() != null
                        ? mutualPair.getMutualState().name()
                        : MutualInterestState.FORMAL_LINKED.name())
                .mutualStateLabel(mutualPair != null && mutualPair.getMutualState() != null
                        ? MutualInterestService.toAdminLabel(mutualPair.getMutualState())
                        : MutualInterestService.toAdminLabel(MutualInterestState.FORMAL_LINKED))
                .fromFamilyAuthorized(fromFamilyAuthorized)
                .toFamilyAuthorized(toFamilyAuthorized)
                .fromVerificationMode(fromVerificationMode)
                .toVerificationMode(toVerificationMode)
                .consentWithdrawn(consentWithdrawn)

                .overallStage(resolvedStage != null && resolvedStage.getOverallStage() != null
                        ? resolvedStage.getOverallStage().name()
                        : null)
                .overallStageLabel(resolvedStage != null ? resolvedStage.getAdminLabel() : null)
                .discussionState(milestoneState != null && milestoneState.getDiscussionState() != null
                        ? milestoneState.getDiscussionState().name()
                        : "NOT_STARTED")
                .milestoneDiscussionLabel(formatMilestoneDiscussionLabel(milestoneState != null ? milestoneState.getDiscussionState() : null))
                .meetingState(milestoneState != null ? milestoneState.getMeetingState() : "NONE")
                .engagementState(milestoneState != null && milestoneState.getEngagementState() != null
                        ? milestoneState.getEngagementState().name()
                        : "NONE")
                .engagementDate(milestoneState != null
                        ? (milestoneState.getEngagementFixedDate() != null
                        ? milestoneState.getEngagementFixedDate()
                        : milestoneState.getEngagementProposedDate())
                        : null)
                .nextMilestoneAction(resolvedStage != null ? resolvedStage.getNextRequiredAction() : null)
                .nextRequiredFamilySide(resolvedStage != null ? resolvedStage.getNextRequiredFamilySide() : null)

                .nikahState(milestoneState != null && milestoneState.getNikahState() != null
                        ? milestoneState.getNikahState().name()
                        : "NONE")
                .nikahDate(milestoneState != null
                        ? (milestoneState.getNikahFixedDate() != null
                        ? milestoneState.getNikahFixedDate()
                        : milestoneState.getNikahProposedDate())
                        : null)
                .nikahVerificationStatus(milestoneState != null && milestoneState.getNikahVerificationStatus() != null
                        ? milestoneState.getNikahVerificationStatus().name()
                        : "NOT_APPLICABLE")
                .relationshipOutcome(milestoneState != null && milestoneState.getRelationshipOutcome() != null
                        ? milestoneState.getRelationshipOutcome().name()
                        : "ACTIVE")
                .outcomeBusinessId(milestoneState != null ? milestoneState.getOutcomeBusinessId() : null)
                .needsReconciliation(reconciliationIssues != null && !reconciliationIssues.isEmpty())
                .reconciliationIssues(reconciliationIssues != null ? List.copyOf(reconciliationIssues) : List.of())

                .build();
    }

    private Instant resolveLastActivityAt(
            Proposal proposal,
            CrmFollowUp latestFollowUp,
            RishtaPipelineNote latestNote
    ) {
        Instant proposalUpdated =
                proposal.getUpdatedAt();

        Instant followUp =
                latestFollowUp != null
                        ? latestFollowUp.getUpdatedAt()
                        : null;

        Instant note =
                latestNote != null
                        ? latestNote.getCreatedAt()
                        : null;

        Instant latest = proposalUpdated;

        if (followUp != null && followUp.isAfter(latest)) {
            latest = followUp;
        }

        if (note != null && note.isAfter(latest)) {
            latest = note;
        }

        return latest;
    }

    private String formatMilestoneDiscussionLabel(DiscussionState state) {
        if (state == null || state == DiscussionState.NOT_STARTED) {
            return null;
        }
        return switch (state) {
            case DISCUSSION_STARTED -> "Accepted Talks Started";
            case DISCUSSION_ONGOING -> "Accepted Family Talks Ongoing";
            case FAMILY_DECISION_PENDING -> "Accepted Family Decision Pending";
            case NOT_STARTED -> null;
        };
    }
}