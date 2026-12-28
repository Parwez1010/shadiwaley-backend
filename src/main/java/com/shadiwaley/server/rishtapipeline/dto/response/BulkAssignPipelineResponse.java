package com.shadiwaley.server.rishtapipeline.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class BulkAssignPipelineResponse {

    private int maxBatchSize;
    private int requestedCount;
    private int succeededCount;
    private int failedCount;
    private boolean capped;
    private UUID targetEmployeeId;
    private String targetEmployeeName;
    private String reasonCode;
    private List<ItemResult> results;

    @Getter
    @Builder
    public static class ItemResult {
        private UUID proposalId;
        private String businessId;
        private boolean success;
        private String errorCode;
        private String message;
        private UUID assignedEmployeeId;
        private String assignedEmployeeName;
    }
}
