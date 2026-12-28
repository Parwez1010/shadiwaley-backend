package com.shadiwaley.server.rishtapipeline.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class BulkAssignPipelinePreviewResponse {

    private long totalMatching;
    private int maxBatchSize;
    private int willProcessCount;
    private boolean capped;
    private List<UUID> sampleProposalIds;
    private List<String> sampleBusinessIds;
}
