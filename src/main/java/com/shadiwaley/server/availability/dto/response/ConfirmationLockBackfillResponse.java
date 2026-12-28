package com.shadiwaley.server.availability.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class ConfirmationLockBackfillResponse {

    private boolean dryRun;
    private boolean applied;
    private boolean pauseConflictingActives;
    private int acceptedProposalsScanned;
    private int locksToCreate;
    private int locksCreated;
    private int conflictsCount;
    private int unlockedConfirmedProposalsCount;
    private int proposalsToPause;
    private int proposalsPaused;
    private List<ConflictItem> conflicts;
    private List<UnlockedConfirmedProposalItem> unlockedConfirmedProposals;

    @Getter
    @Builder
    public static class ConflictItem {
        private UUID profileId;
        private String profileDisplayId;
        private List<UUID> proposalIds;
        private List<String> proposalBusinessIds;
    }

    @Getter
    @Builder
    public static class UnlockedConfirmedProposalItem {
        private UUID proposalId;
        private String proposalBusinessId;
        private UUID fromProfileId;
        private String fromProfileDisplayId;
        private String fromCandidateName;
        private UUID toProfileId;
        private String toProfileDisplayId;
        private String toCandidateName;
        private String status;
        private String note;
    }
}
