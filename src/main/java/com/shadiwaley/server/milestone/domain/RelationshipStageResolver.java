package com.shadiwaley.server.milestone.domain;

import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMeeting;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import lombok.Builder;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class RelationshipStageResolver {

    @Getter
    @Builder
    public static class ResolvedStage {
        private OverallRelationshipStage overallStage;
        private String adminLabel;
        private String customerLabel;
        private String nextRequiredAction;
        private String nextRequiredFamilySide;
        private boolean engagementAllowed;
        private boolean nikahAllowed;
        private List<String> allowedAdminActions;
        private List<String> allowedCustomerActions;
        private String blockedReason;
    }

    public ResolvedStage resolve(
            Proposal proposal,
            RelationshipMilestoneState state,
            RelationshipMeeting activeMeeting,
            boolean consentWithdrawn,
            boolean blocked,
            RelationshipFamilySide viewerSide
    ) {
        ProposalStatus proposalStatus = proposal != null ? proposal.getStatus() : null;
        RelationshipOutcome outcome = state != null && state.getRelationshipOutcome() != null
                ? state.getRelationshipOutcome()
                : RelationshipOutcome.ACTIVE;

        if (outcome == RelationshipOutcome.SUCCESSFULLY_COMPLETED) {
            return ResolvedStage.builder()
                    .overallStage(OverallRelationshipStage.MARRIAGE_SUCCESSFULLY_CLOSED)
                    .adminLabel("Marriage Successfully Closed")
                    .customerLabel("Nikah Completed & Verified")
                    .nextRequiredAction("Relationship completed successfully (" + (state.getOutcomeBusinessId() != null ? state.getOutcomeBusinessId() : "Verified") + ")")
                    .nextRequiredFamilySide("NONE")
                    .engagementAllowed(false)
                    .nikahAllowed(false)
                    .allowedAdminActions(List.of("CORRECT_OUTCOME"))
                    .allowedCustomerActions(List.of())
                    .blockedReason(null)
                    .build();
        }

        if (outcome == RelationshipOutcome.WITHDRAWN_OR_CLOSED) {
            return ResolvedStage.builder()
                    .overallStage(OverallRelationshipStage.RELATIONSHIP_BROKEN)
                    .adminLabel("Broken / Closed Relationship")
                    .customerLabel("Relationship Closed")
                    .nextRequiredAction("Relationship closed — history preserved, active Parda locks applied")
                    .nextRequiredFamilySide("NONE")
                    .engagementAllowed(false)
                    .nikahAllowed(false)
                    .allowedAdminActions(List.of("CORRECT_OUTCOME"))
                    .allowedCustomerActions(List.of())
                    .blockedReason(state != null && state.getOutcomeReason() != null
                            ? state.getOutcomeReason()
                            : "Relationship closed as withdrawn/cancelled.")
                    .build();
        }

        if (outcome == RelationshipOutcome.BROKEN_CANCELLED) {
            boolean plainProposalCancel = ProposalTransitionPolicy.TERMINAL_STATUSES.contains(proposalStatus)
                    && state != null
                    && state.getOutcomeBusinessId() == null;
            if (!plainProposalCancel) {
                return ResolvedStage.builder()
                        .overallStage(OverallRelationshipStage.RELATIONSHIP_BROKEN)
                        .adminLabel("Broken / Closed Relationship")
                        .customerLabel("Relationship Closed")
                        .nextRequiredAction("Relationship closed — history preserved, active Parda locks applied")
                        .nextRequiredFamilySide("NONE")
                        .engagementAllowed(false)
                        .nikahAllowed(false)
                        .allowedAdminActions(List.of("CORRECT_OUTCOME"))
                        .allowedCustomerActions(List.of())
                        .blockedReason(state != null && state.getOutcomeReason() != null
                                ? state.getOutcomeReason()
                                : "Relationship closed as broken/cancelled.")
                        .build();
            }
        }

        if (proposalStatus == null || ProposalTransitionPolicy.TERMINAL_STATUSES.contains(proposalStatus)) {
            String reason = "Relationship is closed (" + (proposalStatus != null ? proposalStatus.name() : "UNKNOWN") + ").";
            return ResolvedStage.builder()
                    .overallStage(OverallRelationshipStage.RELATIONSHIP_CANCELLED)
                    .adminLabel("Relationship Closed")
                    .customerLabel("Relationship Closed")
                    .nextRequiredAction("No further actions available")
                    .nextRequiredFamilySide("NONE")
                    .engagementAllowed(false)
                    .nikahAllowed(false)
                    .allowedAdminActions(List.of())
                    .allowedCustomerActions(List.of())
                    .blockedReason(reason)
                    .build();
        }

        if (blocked) {
            return ResolvedStage.builder()
                    .overallStage(computeRawStage(proposalStatus, state, activeMeeting))
                    .adminLabel("Safety Block Active")
                    .customerLabel("Restricted")
                    .nextRequiredAction("Blocked due to safety restriction")
                    .nextRequiredFamilySide("NONE")
                    .engagementAllowed(false)
                    .nikahAllowed(false)
                    .allowedAdminActions(List.of("CLOSE_RELATIONSHIP_BROKEN"))
                    .allowedCustomerActions(List.of())
                    .blockedReason("A safety block is active between these families.")
                    .build();
        }

        if (consentWithdrawn) {
            return ResolvedStage.builder()
                    .overallStage(computeRawStage(proposalStatus, state, activeMeeting))
                    .adminLabel("Consent Withdrawn (Locked)")
                    .customerLabel("Consent Withdrawn")
                    .nextRequiredAction("Consent was withdrawn — milestone progression locked under Parda rules")
                    .nextRequiredFamilySide("NONE")
                    .engagementAllowed(false)
                    .nikahAllowed(false)
                    .allowedAdminActions(List.of("CLOSE_RELATIONSHIP_BROKEN"))
                    .allowedCustomerActions(List.of())
                    .blockedReason("Family consent has been withdrawn. Milestone progression and private details are locked.")
                    .build();
        }

        boolean eligibleForMeetings = proposalStatus == ProposalStatus.ACCEPTED
                || proposalStatus == ProposalStatus.MEETING_DISCUSSION;
        boolean engagementEligible = proposalStatus == ProposalStatus.ACCEPTED;

        if (!eligibleForMeetings) {
            return ResolvedStage.builder()
                    .overallStage(OverallRelationshipStage.FORMAL_ACCEPTED)
                    .adminLabel("Pre-Discussion (" + proposalStatus.name() + ")")
                    .customerLabel("Awaiting Acceptance")
                    .nextRequiredAction("Accept formal proposal before starting family meetings, engagement, or Nikah")
                    .nextRequiredFamilySide("NONE")
                    .engagementAllowed(false)
                    .nikahAllowed(false)
                    .allowedAdminActions(List.of())
                    .allowedCustomerActions(List.of())
                    .blockedReason("Proposal must reach ACCEPTED (or MEETING_DISCUSSION for initial meeting) before coordinating milestones.")
                    .build();
        }

        OverallRelationshipStage stage = computeRawStage(proposalStatus, state, activeMeeting);
        EngagementState engState = state != null && state.getEngagementState() != null
                ? state.getEngagementState()
                : EngagementState.NONE;
        NikahState nikahState = state != null && state.getNikahState() != null
                ? state.getNikahState()
                : NikahState.NONE;

        boolean nikahEligible = engagementEligible
                && engState != EngagementState.ENGAGEMENT_PROPOSED
                && engState != EngagementState.ENGAGEMENT_CONFIRMATION_PENDING
                && engState != EngagementState.ENGAGEMENT_DATE_FIXED;

        String nextAction;
        String nextSide = "NONE";
        List<String> adminActions = new ArrayList<>();
        List<String> customerActions = new ArrayList<>();

        if (nikahState != NikahState.NONE && nikahState != NikahState.NIKAH_CANCELLED) {
            if (nikahState == NikahState.NIKAH_COMPLETED_VERIFIED) {
                nextAction = "Nikah verified — authorized CRM/Admin may confirm final successful relationship closure";
                nextSide = "NONE";
                adminActions.addAll(List.of("CLOSE_RELATIONSHIP_SUCCESS", "CORRECT_OUTCOME", "CLOSE_RELATIONSHIP_BROKEN"));
            } else if (nikahState == NikahState.NIKAH_VERIFICATION_PENDING) {
                boolean fromComp = state != null && state.isNikahCompletionFromConfirmed();
                boolean toComp = state != null && state.isNikahCompletionToConfirmed();
                nextSide = resolvePendingSide(fromComp, toComp);
                nextAction = "Nikah completion reported — awaiting second-family confirmation & authorized verification review";
                adminActions.addAll(List.of("VERIFY_NIKAH_COMPLETION", "CLOSE_RELATIONSHIP_BROKEN"));
                if (viewerNeedsConfirmation(viewerSide, fromComp, toComp)) {
                    customerActions.add("REPORT_NIKAH_COMPLETION");
                }
            } else if (nikahState == NikahState.NIKAH_DATE_FIXED) {
                nextAction = "Nikah date fixed — report completion after the ceremony";
                nextSide = "NONE";
                adminActions.addAll(List.of("REPORT_NIKAH_COMPLETION", "POSTPONE_NIKAH", "CANCEL_NIKAH", "PROPOSE_MEETING", "CLOSE_RELATIONSHIP_BROKEN"));
                customerActions.addAll(List.of("REPORT_NIKAH_COMPLETION", "POSTPONE_NIKAH", "CANCEL_NIKAH", "PROPOSE_MEETING", "CLOSE_RELATIONSHIP_BROKEN"));
            } else if (nikahState == NikahState.NIKAH_PROPOSED || nikahState == NikahState.NIKAH_CONFIRMATION_PENDING) {
                boolean fromOk = state != null && state.isNikahFromConfirmed();
                boolean toOk = state != null && state.isNikahToConfirmed();
                nextSide = resolvePendingSide(fromOk, toOk);
                nextAction = "Await explicit both-family confirmation to fix Nikah date";
                if (!fromOk) adminActions.add("CONFIRM_NIKAH_FROM");
                if (!toOk) adminActions.add("CONFIRM_NIKAH_TO");
                adminActions.addAll(List.of("PROPOSE_NIKAH", "POSTPONE_NIKAH", "CANCEL_NIKAH", "CLOSE_RELATIONSHIP_BROKEN"));
                if (viewerNeedsConfirmation(viewerSide, fromOk, toOk)) {
                    customerActions.add("CONFIRM_NIKAH");
                }
                customerActions.addAll(List.of("PROPOSE_NIKAH", "POSTPONE_NIKAH", "CANCEL_NIKAH", "CLOSE_RELATIONSHIP_BROKEN"));
            } else {
                // NIKAH_DISCUSSION_STARTED or NIKAH_POSTPONED
                nextAction = "Propose and confirm Nikah date with both families";
                nextSide = "EITHER";
                adminActions.addAll(List.of("PROPOSE_NIKAH", "CANCEL_NIKAH", "PROPOSE_MEETING", "CLOSE_RELATIONSHIP_BROKEN"));
                customerActions.addAll(List.of("PROPOSE_NIKAH", "CANCEL_NIKAH", "PROPOSE_MEETING", "CLOSE_RELATIONSHIP_BROKEN"));
            }
        } else if (engState == EngagementState.ENGAGEMENT_COMPLETED) {
            nextAction = "Engagement completed. Start Nikah discussion or propose Nikah date.";
            nextSide = "EITHER";
            adminActions.addAll(List.of("START_NIKAH_DISCUSSION", "PROPOSE_NIKAH", "PROPOSE_MEETING", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));
            customerActions.addAll(List.of("START_NIKAH_DISCUSSION", "PROPOSE_NIKAH", "PROPOSE_MEETING", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));
        } else if (engState == EngagementState.ENGAGEMENT_DATE_FIXED) {
            nextAction = "Engagement date fixed — complete engagement after the ceremony";
            nextSide = "NONE";
            adminActions.addAll(List.of("COMPLETE_ENGAGEMENT", "POSTPONE_ENGAGEMENT", "CANCEL_ENGAGEMENT", "PROPOSE_MEETING", "CLOSE_RELATIONSHIP_BROKEN"));
            customerActions.addAll(List.of("COMPLETE_ENGAGEMENT", "POSTPONE_ENGAGEMENT", "CANCEL_ENGAGEMENT", "PROPOSE_MEETING", "CLOSE_RELATIONSHIP_BROKEN"));
        } else if (engState == EngagementState.ENGAGEMENT_PROPOSED
                || engState == EngagementState.ENGAGEMENT_CONFIRMATION_PENDING) {
            boolean fromOk = state != null && state.isEngagementFromConfirmed();
            boolean toOk = state != null && state.isEngagementToConfirmed();
            nextSide = resolvePendingSide(fromOk, toOk);
            nextAction = "Await explicit both-family confirmation to fix engagement date";

            if (!fromOk) adminActions.add("CONFIRM_ENGAGEMENT_FROM");
            if (!toOk) adminActions.add("CONFIRM_ENGAGEMENT_TO");
            adminActions.addAll(List.of("PROPOSE_ENGAGEMENT", "POSTPONE_ENGAGEMENT", "CANCEL_ENGAGEMENT", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));

            if (viewerNeedsConfirmation(viewerSide, fromOk, toOk)) {
                customerActions.add("CONFIRM_ENGAGEMENT");
            }
            customerActions.addAll(List.of("PROPOSE_ENGAGEMENT", "POSTPONE_ENGAGEMENT", "CANCEL_ENGAGEMENT", "CLOSE_RELATIONSHIP_BROKEN"));
        } else {
            MeetingStatus meetingStatus = activeMeeting != null ? activeMeeting.getStatus() : null;
            if (meetingStatus == MeetingStatus.SCHEDULED) {
                nextAction = "Conduct scheduled family meeting and record its outcome";
                nextSide = "NONE";
                adminActions.addAll(List.of("COMPLETE_MEETING", "RESCHEDULE_MEETING", "CANCEL_MEETING", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));
                customerActions.addAll(List.of("COMPLETE_MEETING", "RESCHEDULE_MEETING", "CANCEL_MEETING", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));
            } else if (meetingStatus == MeetingStatus.PROPOSED
                    || meetingStatus == MeetingStatus.AWAITING_CONFIRMATION
                    || meetingStatus == MeetingStatus.POSTPONED) {
                boolean fromOk = activeMeeting.isFromConfirmed();
                boolean toOk = activeMeeting.isToConfirmed();
                nextSide = resolvePendingSide(fromOk, toOk);
                nextAction = "Confirm family meeting schedule for both families";
                if (!fromOk) adminActions.add("CONFIRM_MEETING_FROM");
                if (!toOk) adminActions.add("CONFIRM_MEETING_TO");
                adminActions.addAll(List.of("RESCHEDULE_MEETING", "CANCEL_MEETING", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));

                if (viewerNeedsConfirmation(viewerSide, fromOk, toOk)) {
                    customerActions.add("CONFIRM_MEETING");
                }
                customerActions.addAll(List.of("RESCHEDULE_MEETING", "CANCEL_MEETING", "UPDATE_DISCUSSION", "CLOSE_RELATIONSHIP_BROKEN"));
            } else {
                adminActions.addAll(List.of("UPDATE_DISCUSSION", "PROPOSE_MEETING"));
                customerActions.addAll(List.of("UPDATE_DISCUSSION", "PROPOSE_MEETING"));

                if (engagementEligible) {
                    adminActions.add("CLOSE_RELATIONSHIP_BROKEN");
                    customerActions.add("CLOSE_RELATIONSHIP_BROKEN");
                }

                if (engState == EngagementState.ENGAGEMENT_BEING_DISCUSSED
                        || engState == EngagementState.ENGAGEMENT_POSTPONED) {
                    nextAction = "Propose engagement date once families align";
                    nextSide = "EITHER";
                } else if (state != null && "MEETING_COMPLETED".equals(state.getMeetingState())) {
                    nextAction = engagementEligible
                            ? "Schedule another meeting, start engagement, or begin Nikah discussion"
                            : "Accept formal proposal before starting engagement or Nikah";
                    nextSide = "EITHER";
                } else {
                    nextAction = "Coordinate family discussion or propose first family meeting";
                    nextSide = "EITHER";
                }
            }

            if (engagementEligible) {
                if (engState != EngagementState.ENGAGEMENT_BEING_DISCUSSED) {
                    adminActions.add("START_ENGAGEMENT_DISCUSSION");
                    customerActions.add("START_ENGAGEMENT_DISCUSSION");
                }
                adminActions.add("PROPOSE_ENGAGEMENT");
                customerActions.add("PROPOSE_ENGAGEMENT");
                if (engState == EngagementState.ENGAGEMENT_BEING_DISCUSSED
                        || engState == EngagementState.ENGAGEMENT_POSTPONED) {
                    adminActions.add("CANCEL_ENGAGEMENT");
                    customerActions.add("CANCEL_ENGAGEMENT");
                }
                if (nikahEligible) {
                    adminActions.addAll(List.of("START_NIKAH_DISCUSSION", "PROPOSE_NIKAH"));
                    customerActions.addAll(List.of("START_NIKAH_DISCUSSION", "PROPOSE_NIKAH"));
                }
            }
        }

        return ResolvedStage.builder()
                .overallStage(stage)
                .adminLabel(toAdminLabel(stage))
                .customerLabel(toCustomerLabel(stage))
                .nextRequiredAction(nextAction)
                .nextRequiredFamilySide(nextSide)
                .engagementAllowed(engagementEligible)
                .nikahAllowed(nikahEligible)
                .allowedAdminActions(List.copyOf(adminActions))
                .allowedCustomerActions(List.copyOf(customerActions))
                .blockedReason(null)
                .build();
    }

    private OverallRelationshipStage computeRawStage(
            ProposalStatus proposalStatus,
            RelationshipMilestoneState state,
            RelationshipMeeting activeMeeting
    ) {
        RelationshipOutcome outcome = state != null && state.getRelationshipOutcome() != null
                ? state.getRelationshipOutcome()
                : RelationshipOutcome.ACTIVE;
        if (outcome == RelationshipOutcome.SUCCESSFULLY_COMPLETED) {
            return OverallRelationshipStage.MARRIAGE_SUCCESSFULLY_CLOSED;
        }
        if (outcome == RelationshipOutcome.WITHDRAWN_OR_CLOSED) {
            return OverallRelationshipStage.RELATIONSHIP_BROKEN;
        }
        if (outcome == RelationshipOutcome.BROKEN_CANCELLED) {
            boolean plainProposalCancel = ProposalTransitionPolicy.TERMINAL_STATUSES.contains(proposalStatus)
                    && state != null
                    && state.getOutcomeBusinessId() == null;
            return plainProposalCancel
                    ? OverallRelationshipStage.RELATIONSHIP_CANCELLED
                    : OverallRelationshipStage.RELATIONSHIP_BROKEN;
        }
        if (ProposalTransitionPolicy.TERMINAL_STATUSES.contains(proposalStatus)) {
            return OverallRelationshipStage.RELATIONSHIP_CANCELLED;
        }

        NikahState nikahState = state != null && state.getNikahState() != null
                ? state.getNikahState()
                : NikahState.NONE;
        if (nikahState != NikahState.NONE && nikahState != NikahState.NIKAH_CANCELLED) {
            return switch (nikahState) {
                case NIKAH_COMPLETED_VERIFIED -> OverallRelationshipStage.NIKAH_COMPLETED_VERIFIED;
                case NIKAH_VERIFICATION_PENDING -> OverallRelationshipStage.NIKAH_VERIFICATION_PENDING;
                case NIKAH_DATE_FIXED -> OverallRelationshipStage.NIKAH_DATE_FIXED;
                case NIKAH_PROPOSED, NIKAH_CONFIRMATION_PENDING -> OverallRelationshipStage.NIKAH_PROPOSED;
                case NIKAH_DISCUSSION_STARTED, NIKAH_POSTPONED -> OverallRelationshipStage.NIKAH_DISCUSSION;
                default -> OverallRelationshipStage.NIKAH_DISCUSSION;
            };
        }

        EngagementState engState = state != null && state.getEngagementState() != null
                ? state.getEngagementState()
                : EngagementState.NONE;
        if (engState == EngagementState.ENGAGEMENT_COMPLETED) {
            return OverallRelationshipStage.ENGAGEMENT_COMPLETED;
        }
        if (engState == EngagementState.ENGAGEMENT_DATE_FIXED) {
            return OverallRelationshipStage.ENGAGEMENT_DATE_FIXED;
        }
        if (engState == EngagementState.ENGAGEMENT_PROPOSED
                || engState == EngagementState.ENGAGEMENT_CONFIRMATION_PENDING) {
            return OverallRelationshipStage.ENGAGEMENT_PROPOSED;
        }
        if (engState == EngagementState.ENGAGEMENT_BEING_DISCUSSED
                || engState == EngagementState.ENGAGEMENT_POSTPONED) {
            return OverallRelationshipStage.ENGAGEMENT_DISCUSSION;
        }

        if (activeMeeting != null) {
            if (activeMeeting.getStatus() == MeetingStatus.SCHEDULED) {
                return OverallRelationshipStage.MEETING_SCHEDULED;
            }
            if (activeMeeting.getStatus() == MeetingStatus.PROPOSED
                    || activeMeeting.getStatus() == MeetingStatus.AWAITING_CONFIRMATION
                    || activeMeeting.getStatus() == MeetingStatus.POSTPONED) {
                return OverallRelationshipStage.MEETING_PROPOSED;
            }
            if (activeMeeting.getStatus() == MeetingStatus.COMPLETED) {
                return OverallRelationshipStage.MEETING_COMPLETED;
            }
        }
        if (state != null && "MEETING_COMPLETED".equals(state.getMeetingState())) {
            return OverallRelationshipStage.MEETING_COMPLETED;
        }
        if (state != null && state.getDiscussionState() != null && state.getDiscussionState() != DiscussionState.NOT_STARTED) {
            return OverallRelationshipStage.DISCUSSION_ONGOING;
        }
        if (proposalStatus == ProposalStatus.MEETING_DISCUSSION) {
            return OverallRelationshipStage.DISCUSSION_ONGOING;
        }
        return OverallRelationshipStage.FORMAL_ACCEPTED;
    }

    private String resolvePendingSide(boolean fromConfirmed, boolean toConfirmed) {
        if (!fromConfirmed && !toConfirmed) return "BOTH";
        if (!fromConfirmed) return RelationshipFamilySide.FROM_FAMILY.name();
        if (!toConfirmed) return RelationshipFamilySide.TO_FAMILY.name();
        return "NONE";
    }

    private boolean viewerNeedsConfirmation(RelationshipFamilySide viewerSide, boolean fromOk, boolean toOk) {
        if (viewerSide == null) {
            return false;
        }
        return (viewerSide == RelationshipFamilySide.FROM_FAMILY && !fromOk)
                || (viewerSide == RelationshipFamilySide.TO_FAMILY && !toOk);
    }

    public static String toAdminLabel(OverallRelationshipStage stage) {
        if (stage == null) return "Formal Accepted";
        return switch (stage) {
            case FORMAL_ACCEPTED -> "Formal Accepted";
            case DISCUSSION_ONGOING -> "Accepted Family Talks";
            case MEETING_PROPOSED -> "Meeting Proposed";
            case MEETING_SCHEDULED -> "Meeting Scheduled";
            case MEETING_COMPLETED -> "Meeting Completed";
            case ENGAGEMENT_DISCUSSION -> "Engagement Discussion";
            case ENGAGEMENT_PROPOSED -> "Engagement Proposed";
            case ENGAGEMENT_DATE_FIXED -> "Engagement Date Fixed";
            case ENGAGEMENT_COMPLETED -> "Engagement Completed";
            case NIKAH_DISCUSSION -> "Nikah Discussion";
            case NIKAH_PROPOSED -> "Nikah Proposed";
            case NIKAH_DATE_FIXED -> "Nikah Date Fixed";
            case NIKAH_VERIFICATION_PENDING -> "Nikah Verification Pending";
            case NIKAH_COMPLETED_VERIFIED -> "Nikah Verified";
            case MARRIAGE_SUCCESSFULLY_CLOSED -> "Marriage Successfully Closed";
            case RELATIONSHIP_BROKEN -> "Broken / Closed";
            case RELATIONSHIP_CANCELLED -> "Relationship Closed";
        };
    }

    public static String toCustomerLabel(OverallRelationshipStage stage) {
        if (stage == null) return "Accepted";
        return switch (stage) {
            case FORMAL_ACCEPTED -> "Accepted — Ready for Discussion";
            case DISCUSSION_ONGOING -> "Family Discussions Ongoing";
            case MEETING_PROPOSED -> "Meeting Proposed (Awaiting Confirmation)";
            case MEETING_SCHEDULED -> "Family Meeting Scheduled";
            case MEETING_COMPLETED -> "Meeting Completed";
            case ENGAGEMENT_DISCUSSION -> "Discussing Engagement";
            case ENGAGEMENT_PROPOSED -> "Engagement Date Proposed";
            case ENGAGEMENT_DATE_FIXED -> "Engagement Date Fixed";
            case ENGAGEMENT_COMPLETED -> "Engagement Completed";
            case NIKAH_DISCUSSION -> "Discussing Nikah";
            case NIKAH_PROPOSED -> "Nikah Date Proposed";
            case NIKAH_DATE_FIXED -> "Nikah Date Fixed";
            case NIKAH_VERIFICATION_PENDING -> "Nikah Completion Under Verification";
            case NIKAH_COMPLETED_VERIFIED -> "Nikah Completed & Verified";
            case MARRIAGE_SUCCESSFULLY_CLOSED -> "Nikah Completed & Closed";
            case RELATIONSHIP_BROKEN -> "Relationship Closed";
            case RELATIONSHIP_CANCELLED -> "Closed";
        };
    }
}
