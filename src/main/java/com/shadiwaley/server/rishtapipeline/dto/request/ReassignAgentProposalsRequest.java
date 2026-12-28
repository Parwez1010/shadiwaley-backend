package com.shadiwaley.server.rishtapipeline.dto.request;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class ReassignAgentProposalsRequest {

    private UUID fromEmployeeId;
    private UUID toEmployeeId;
    private String reason;
    private boolean dryRun = false;
    private Integer limit;
}
