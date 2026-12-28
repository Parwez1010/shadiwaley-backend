package com.shadiwaley.server.rishtapipeline.dto.response;

import com.shadiwaley.server.availability.dto.response.ConfirmationLockBackfillResponse;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class RishtaReconciliationOverviewResponse {

    private RishtaReconciliationReportResponse reconciliationReport;
    private ConfirmationLockBackfillResponse confirmationLockDryRun;
    private long flaggedProposalCount;
}
