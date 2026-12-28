package com.shadiwaley.server.crm.recommendation.domain;

import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Component
public class RecommendationLifecycleManager {

    private static final Map<RecommendationStatus, Set<RecommendationStatus>> ALLOWED_TRANSITIONS = Map.of(
            RecommendationStatus.PREPARED, EnumSet.of(
                    RecommendationStatus.PREPARED,
                    RecommendationStatus.AWAITING_FEEDBACK,
                    RecommendationStatus.CLOSED
            ),
            RecommendationStatus.AWAITING_FEEDBACK, EnumSet.of(
                    RecommendationStatus.AWAITING_FEEDBACK,
                    RecommendationStatus.INTERESTED,
                    RecommendationStatus.NOT_INTERESTED,
                    RecommendationStatus.MAYBE,
                    RecommendationStatus.NEED_MORE_INFO,
                    RecommendationStatus.CLOSED
            ),
            RecommendationStatus.INTERESTED, EnumSet.of(
                    RecommendationStatus.INTERESTED,
                    RecommendationStatus.AWAITING_FEEDBACK,
                    RecommendationStatus.NOT_INTERESTED,
                    RecommendationStatus.CLOSED
            ),
            RecommendationStatus.NOT_INTERESTED, EnumSet.of(
                    RecommendationStatus.NOT_INTERESTED,
                    RecommendationStatus.PREPARED,
                    RecommendationStatus.CLOSED
            ),
            RecommendationStatus.MAYBE, EnumSet.of(
                    RecommendationStatus.MAYBE,
                    RecommendationStatus.AWAITING_FEEDBACK,
                    RecommendationStatus.INTERESTED,
                    RecommendationStatus.NOT_INTERESTED,
                    RecommendationStatus.NEED_MORE_INFO,
                    RecommendationStatus.CLOSED
            ),
            RecommendationStatus.NEED_MORE_INFO, EnumSet.of(
                    RecommendationStatus.NEED_MORE_INFO,
                    RecommendationStatus.AWAITING_FEEDBACK,
                    RecommendationStatus.INTERESTED,
                    RecommendationStatus.NOT_INTERESTED,
                    RecommendationStatus.MAYBE,
                    RecommendationStatus.CLOSED
            ),
            RecommendationStatus.CLOSED, EnumSet.of(
                    RecommendationStatus.CLOSED,
                    RecommendationStatus.PREPARED
            )
    );

    public void validateTransition(
            RecommendationStatus fromStatus,
            RecommendationStatus toStatus,
            RecommendationEventType eventType
    ) {
        if (toStatus == null) {
            throw new IllegalArgumentException("Target recommendation status cannot be null");
        }

        if (fromStatus == null) {
            if (toStatus != RecommendationStatus.PREPARED) {
                throw new IllegalStateException("Initial recommendation status must be PREPARED, was: " + toStatus);
            }
            return;
        }

        Set<RecommendationStatus> allowed = ALLOWED_TRANSITIONS.get(fromStatus);
        if (allowed == null || !allowed.contains(toStatus)) {
            throw new IllegalStateException(String.format(
                    "Invalid recommendation status transition from %s to %s for event %s",
                    fromStatus, toStatus, eventType
            ));
        }

        // Specific domain transition constraints
        if (fromStatus == RecommendationStatus.PREPARED && toStatus == RecommendationStatus.AWAITING_FEEDBACK) {
            if (eventType != RecommendationEventType.MANUAL_SEND_CONFIRMED) {
                throw new IllegalStateException("Transition from PREPARED to AWAITING_FEEDBACK requires MANUAL_SEND_CONFIRMED event");
            }
        }

        if (fromStatus == RecommendationStatus.NOT_INTERESTED && toStatus == RecommendationStatus.PREPARED) {
            if (eventType != RecommendationEventType.RECONSIDERED && eventType != RecommendationEventType.RESHARED) {
                throw new IllegalStateException("Reconsidering a previously rejected recommendation requires RECONSIDERED or RESHARED event");
            }
        }
    }

    public void validateFormalLinkedGuard(
            CrmMatchRecommendation recommendation,
            RecommendationStatus targetStatus,
            RecommendationEventType eventType
    ) {
        if (recommendation == null) {
            return;
        }

        boolean hasFormalWorkflow = recommendation.getFormalProposal() != null || recommendation.getFormalRishtaRequest() != null;
        if (!hasFormalWorkflow) {
            return;
        }

        if (eventType == RecommendationEventType.RESHARED || eventType == RecommendationEventType.RECONSIDERED) {
            throw new IllegalStateException(
                    "Recommendation is linked to an active formal workflow (Proposal/RishtaRequest) and cannot be reshared or reconsidered"
            );
        }

        if (targetStatus == RecommendationStatus.PREPARED
                || targetStatus == RecommendationStatus.AWAITING_FEEDBACK
                || targetStatus == RecommendationStatus.MAYBE
                || targetStatus == RecommendationStatus.NEED_MORE_INFO) {
            throw new IllegalStateException(String.format(
                    "Recommendation is linked to an active formal workflow (Proposal/RishtaRequest) and cannot be transitioned to %s",
                    targetStatus
            ));
        }
    }

    public boolean canReshareRecommendation(CrmMatchRecommendation recommendation) {
        if (recommendation == null) {
            return true;
        }
        if (recommendation.getFormalProposal() != null || recommendation.getFormalRishtaRequest() != null) {
            return false;
        }
        return canReshare(recommendation.getCurrentStatus());
    }

    public boolean canReshare(RecommendationStatus currentStatus) {
        if (currentStatus == null) {
            return true;
        }
        return switch (currentStatus) {
            case NOT_INTERESTED, CLOSED -> true;
            case PREPARED, AWAITING_FEEDBACK, MAYBE, NEED_MORE_INFO, INTERESTED -> false;
        };
    }

    public String getReshareBlockReasonForRecommendation(CrmMatchRecommendation recommendation) {
        if (recommendation == null) {
            return null;
        }
        if (recommendation.getFormalProposal() != null || recommendation.getFormalRishtaRequest() != null) {
            return "Profile is currently progressing in a formal Rishta Request / Proposal and cannot be reshared.";
        }
        return getReshareBlockReason(recommendation.getCurrentStatus());
    }

    public String getReshareBlockReason(RecommendationStatus currentStatus) {
        if (canReshare(currentStatus)) {
            return null;
        }
        return switch (currentStatus) {
            case PREPARED -> "Recommendation is currently prepared and awaiting manual sending.";
            case AWAITING_FEEDBACK -> "Recommendation was recently shared and is currently awaiting customer feedback.";
            case MAYBE -> "Customer is currently evaluating this profile (Maybe). Resolve pending follow-up first.";
            case NEED_MORE_INFO -> "Additional information or photos are currently requested for this profile.";
            case INTERESTED -> "Customer has already expressed interest in this candidate.";
            default -> "Profile cannot be reshared in status " + currentStatus;
        };
    }
}

