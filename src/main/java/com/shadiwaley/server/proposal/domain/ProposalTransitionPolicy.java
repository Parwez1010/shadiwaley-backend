package com.shadiwaley.server.proposal.domain;

import com.shadiwaley.server.common.exception.InvalidLifecycleTransitionException;
import com.shadiwaley.server.common.validation.TextEvidenceValidator;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ProposalTransitionPolicy {

    public static final Set<ProposalStatus> ACTIVE_STATUSES = EnumSet.of(
            ProposalStatus.SENT,
            ProposalStatus.VIEWED,
            ProposalStatus.INTERESTED,
            ProposalStatus.SHORTLISTED,
            ProposalStatus.MEETING_DISCUSSION,
            ProposalStatus.ACCEPTED
    );

    public static final Set<ProposalStatus> TERMINAL_STATUSES = EnumSet.of(
            ProposalStatus.NOT_INTERESTED,
            ProposalStatus.REJECTED,
            ProposalStatus.CANCELLED,
            ProposalStatus.EXPIRED
    );

    private static final Map<ProposalStatus, List<ProposalStatus>> ALLOWED_TRANSITIONS;

    static {
        Map<ProposalStatus, List<ProposalStatus>> map = new EnumMap<>(ProposalStatus.class);
        map.put(ProposalStatus.SENT, List.of(
                ProposalStatus.VIEWED,
                ProposalStatus.INTERESTED,
                ProposalStatus.SHORTLISTED,
                ProposalStatus.MEETING_DISCUSSION,
                ProposalStatus.ACCEPTED,
                ProposalStatus.NOT_INTERESTED,
                ProposalStatus.REJECTED,
                ProposalStatus.CANCELLED,
                ProposalStatus.EXPIRED
        ));
        map.put(ProposalStatus.VIEWED, List.of(
                ProposalStatus.INTERESTED,
                ProposalStatus.SHORTLISTED,
                ProposalStatus.MEETING_DISCUSSION,
                ProposalStatus.ACCEPTED,
                ProposalStatus.NOT_INTERESTED,
                ProposalStatus.REJECTED,
                ProposalStatus.CANCELLED,
                ProposalStatus.EXPIRED
        ));
        map.put(ProposalStatus.INTERESTED, List.of(
                ProposalStatus.SHORTLISTED,
                ProposalStatus.MEETING_DISCUSSION,
                ProposalStatus.ACCEPTED,
                ProposalStatus.NOT_INTERESTED,
                ProposalStatus.REJECTED,
                ProposalStatus.CANCELLED,
                ProposalStatus.EXPIRED
        ));
        map.put(ProposalStatus.SHORTLISTED, List.of(
                ProposalStatus.MEETING_DISCUSSION,
                ProposalStatus.ACCEPTED,
                ProposalStatus.NOT_INTERESTED,
                ProposalStatus.REJECTED,
                ProposalStatus.CANCELLED,
                ProposalStatus.EXPIRED
        ));
        map.put(ProposalStatus.MEETING_DISCUSSION, List.of(
                ProposalStatus.ACCEPTED,
                ProposalStatus.NOT_INTERESTED,
                ProposalStatus.REJECTED,
                ProposalStatus.CANCELLED,
                ProposalStatus.EXPIRED
        ));
        map.put(ProposalStatus.ACCEPTED, List.of(
                ProposalStatus.CANCELLED
        ));
        map.put(ProposalStatus.NOT_INTERESTED, List.of());
        map.put(ProposalStatus.REJECTED, List.of());
        map.put(ProposalStatus.CANCELLED, List.of());
        map.put(ProposalStatus.EXPIRED, List.of());
        ALLOWED_TRANSITIONS = Map.copyOf(map);
    }

    public List<ProposalStatus> allowedTargets(ProposalStatus current) {
        if (current == null) {
            return List.of(ProposalStatus.SENT);
        }
        return ALLOWED_TRANSITIONS.getOrDefault(current, List.of());
    }

    public boolean isTerminal(ProposalStatus status) {
        return status != null && TERMINAL_STATUSES.contains(status);
    }

    public boolean isActive(ProposalStatus status) {
        return status != null && ACTIVE_STATUSES.contains(status);
    }

    public void validateTransition(ProposalStatus from, ProposalStatus to, String note) {
        if (to == null) {
            throw new IllegalArgumentException("Target proposal status is required.");
        }

        if (from == null) {
            if (to != ProposalStatus.SENT && to != ProposalStatus.ACCEPTED) {
                throw new InvalidLifecycleTransitionException(
                        "Initial proposal status cannot be " + to + "."
                );
            }
            return;
        }

        if (from == to) {
            return;
        }

        if (isTerminal(from)) {
            throw new InvalidLifecycleTransitionException(
                    "TERMINAL_PROPOSAL_STATE",
                    "Proposal is in terminal status " + from + " and cannot transition to " + to + "."
            );
        }

        List<ProposalStatus> allowed = allowedTargets(from);
        if (!allowed.contains(to)) {
            throw new InvalidLifecycleTransitionException(
                    "Invalid proposal status transition from " + from + " to " + to
                            + ". Allowed next statuses: " + allowed + "."
            );
        }

        if ((to == ProposalStatus.CANCELLED || to == ProposalStatus.NOT_INTERESTED)
                && TextEvidenceValidator.isMissingOrTrivial(note, TextEvidenceValidator.DEFAULT_MIN_LENGTH)) {
            if (to == ProposalStatus.CANCELLED) {
                throw new InvalidLifecycleTransitionException(
                        "CANCELLATION_REASON_REQUIRED",
                        "Cancelling a proposal requires a meaningful documented reason note (at least 4 non-trivial characters)."
                );
            }
            throw new InvalidLifecycleTransitionException(
                    "DECLINE_REASON_REQUIRED",
                    "Marking a proposal NOT_INTERESTED requires a meaningful documented reason note (at least 4 non-trivial characters)."
            );
        }
    }
}
