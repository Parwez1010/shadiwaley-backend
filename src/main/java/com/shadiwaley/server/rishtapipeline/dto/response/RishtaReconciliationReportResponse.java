package com.shadiwaley.server.rishtapipeline.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class RishtaReconciliationReportResponse {

    private Instant generatedAt;
    private boolean readOnlyDryRun;
    private long totalProposalsScanned;
    private long totalRishtaRequestsScanned;
    private long totalCrmCasesScanned;
    private int totalIssues;
    private Map<String, Long> issuesByCategory;
    private List<ReconciliationFinding> issues;

    @Getter
    @Builder
    public static class ReconciliationFinding {
        private String category;
        private String severity;
        private String entityType;
        private UUID entityId;
        private String businessId;
        private String relatedBusinessId;
        private String expectedInvariant;
        private String observedState;
        private String proposedRemediation;
    }
}
