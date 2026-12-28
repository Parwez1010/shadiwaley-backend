package com.shadiwaley.server.proposal.dto.response;

import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class ProposalResponse {

    private UUID proposalId;
    private String businessId;
    private String proposalBusinessId;

    private UUID fromProfileId;
    private String fromProfileBusinessId;

    private UUID toProfileId;
    private String toProfileBusinessId;

    private UUID crmCaseId;
    private String crmCaseBusinessId;

    private UUID rishtaRequestId;
    private String rishtaRequestBusinessId;

    private ProposalStatus status;
    private ProposalDispatchChannel dispatchChannel;
    private ProposalSourceType sourceType;

    private String note;
    private Integer matchScore;

    private boolean shareProfilePhoto;

    private String dispatchedByName;
    private Instant dispatchedAt;

    private LifecycleActorType lastUpdatedByActorType;
    private String lastUpdatedByName;
    private Instant lastUpdatedAt;

    private List<ProposalStatus> allowedNextStatuses;
    private boolean terminal;
}