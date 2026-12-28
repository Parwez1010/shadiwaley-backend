package com.shadiwaley.server.rishtapipeline.dto.request;

import com.shadiwaley.server.milestone.domain.MilestonePipelineFilter;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhaseFilter;
import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class BulkAssignPipelineRequest {

    private List<UUID> proposalIds;
    private boolean matchFilter;
    private UUID assignedEmployeeId;
    private String note;
    private Integer limit;

    // Filter fields when matchFilter = true
    private String search;
    private RishtaPipelineStage stage;
    private ProposalStatus status;
    private UUID crmEmployeeId;
    private UUID fromProfileId;
    private UUID toProfileId;
    private String district;
    private String side;
    private String planCode;
    private String paymentStatus;
    private String subscriptionStatus;
    private Boolean overdueOnly;
    private Boolean unassignedOnly;
    private Boolean needsReconciliationOnly;
    private ProposalSourceType sourceType;
    private LocalDate fromDate;
    private LocalDate toDate;
    private MilestonePipelineFilter milestoneFilter;
    private RishtaLifecyclePhaseFilter phase = RishtaLifecyclePhaseFilter.ACTIVE;
    private Boolean pausedOnly;
}
