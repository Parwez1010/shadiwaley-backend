package com.shadiwaley.server.mutualinterest.domain;

/**
 * Pure deterministic evaluator computing canonical MutualInterestState
 * from independent Family A / Family B decisions, consent checks, blocks, and formal links.
 */
public final class MutualInterestEvaluator {

    private MutualInterestEvaluator() {
    }

    public record EvaluationInput(
            SideInterestDecision sideADecision,
            boolean sideAAuthorized,
            boolean sideAConsentWithdrawn,
            SideInterestDecision sideBDecision,
            boolean sideBAuthorized,
            boolean sideBConsentWithdrawn,
            boolean pairBlocked,
            boolean profilesEligible,
            boolean activeFormalLinked,
            String ineligibilityReason
    ) {
    }

    public record EvaluationResult(
            MutualInterestState state,
            String reason
    ) {
    }

    public static EvaluationResult evaluate(EvaluationInput input) {
        if (input.pairBlocked()) {
            return new EvaluationResult(
                    MutualInterestState.BLOCKED_OR_INELIGIBLE,
                    "Relationship is restricted due to a safety block between families"
            );
        }

        if (input.sideAConsentWithdrawn() || input.sideBConsentWithdrawn()) {
            return new EvaluationResult(
                    MutualInterestState.INTEREST_WITHDRAWN,
                    "Family or Wali consent has been withdrawn"
            );
        }

        if (input.activeFormalLinked()) {
            return new EvaluationResult(
                    MutualInterestState.FORMAL_LINKED,
                    "Formal Proposal or Rishta is already active for this pair"
            );
        }

        SideInterestDecision sideA = input.sideADecision() != null ? input.sideADecision() : SideInterestDecision.NO_RESPONSE;
        SideInterestDecision sideB = input.sideBDecision() != null ? input.sideBDecision() : SideInterestDecision.NO_RESPONSE;

        if (sideA == SideInterestDecision.REJECTED || sideB == SideInterestDecision.REJECTED) {
            return new EvaluationResult(
                    MutualInterestState.ONE_SIDE_REJECTED,
                    "One family declined progression for this pair"
            );
        }

        if (sideA == SideInterestDecision.WITHDRAWN || sideB == SideInterestDecision.WITHDRAWN) {
            return new EvaluationResult(
                    MutualInterestState.INTEREST_WITHDRAWN,
                    "Previously expressed interest was withdrawn"
            );
        }

        if (sideA == SideInterestDecision.INTERESTED && sideB == SideInterestDecision.INTERESTED) {
            if (!input.profilesEligible()) {
                return new EvaluationResult(
                        MutualInterestState.BOTH_INTERESTED_VALIDATION_REQUIRED,
                        input.ineligibilityReason() != null && !input.ineligibilityReason().isBlank()
                                ? input.ineligibilityReason()
                                : "Both families expressed interest; profile eligibility validation required"
                );
            }
            if (!input.sideAAuthorized() || !input.sideBAuthorized()) {
                String missing = (!input.sideAAuthorized() && !input.sideBAuthorized())
                        ? "Both families require active Wali/family authorization"
                        : (!input.sideAAuthorized()
                                ? "Family A requires active Wali/family authorization"
                                : "Family B requires active Wali/family authorization");
                return new EvaluationResult(MutualInterestState.AUTHORIZATION_PENDING, missing);
            }
            return new EvaluationResult(
                    MutualInterestState.ELIGIBLE_FOR_FORMAL,
                    "Both families expressed verified mutual interest with active Wali/family authorization"
            );
        }

        if (sideA == SideInterestDecision.INTERESTED) {
            if (!input.profilesEligible()) {
                return new EvaluationResult(
                        MutualInterestState.BLOCKED_OR_INELIGIBLE,
                        input.ineligibilityReason() != null ? input.ineligibilityReason() : "Profile ineligible"
                );
            }
            return new EvaluationResult(
                    MutualInterestState.FAMILY_A_INTERESTED,
                    input.sideAAuthorized()
                            ? "Family A confirmed interest; awaiting Family B response"
                            : "Family A interested (Wali/family authorization still required before formal conversion)"
            );
        }

        if (sideB == SideInterestDecision.INTERESTED) {
            if (!input.profilesEligible()) {
                return new EvaluationResult(
                        MutualInterestState.BLOCKED_OR_INELIGIBLE,
                        input.ineligibilityReason() != null ? input.ineligibilityReason() : "Profile ineligible"
                );
            }
            return new EvaluationResult(
                    MutualInterestState.FAMILY_B_INTERESTED,
                    input.sideBAuthorized()
                            ? "Family B confirmed interest; awaiting Family A response"
                            : "Family B interested (Wali/family authorization still required before formal conversion)"
            );
        }

        if (!input.profilesEligible()) {
            return new EvaluationResult(
                    MutualInterestState.BLOCKED_OR_INELIGIBLE,
                    input.ineligibilityReason() != null ? input.ineligibilityReason() : "Profile ineligible"
            );
        }

        return new EvaluationResult(
                MutualInterestState.NO_INTEREST,
                "No confirmed interest recorded from either family yet"
        );
    }
}
