package com.shadiwaley.server.rishtapipeline.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class LegacyCaseBackfillResponse {
    private boolean dryRun;
    private boolean applied;
    private long totalMissingCrmCaseBefore;
    private int scanned;
    private int linkedExistingCase;
    private int createdNewCase;
    private int autoAssigned;
    private int leftUnassigned;
    private int failed;
    private long totalRemainingMissingCrmCase;
    private List<String> sampleProposalBusinessIds;
}
