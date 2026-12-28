package com.shadiwaley.server.rishtapipeline.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class RishtaPipelineSummaryResponse {

    private long total;

    private long activePhaseCount;
    private long pausedPhaseCount;
    private long confirmedPhaseCount;
    private long closedPhaseCount;

    private long sent;
    private long viewed;
    private long interested;
    private long discussion;
    private long accepted;
    private long notInterested;
    private long rejected;
    private long closed;
    private long overdue;

    private long nikahScheduled;
    private long nikahVerificationPending;
    private long engagementFixed;
    private long unassignedCount;
    private long successfullyCompleted;
    private long brokenCancelled;

    private BigDecimal conversionRate;
    private BigDecimal interestRate;
}