package com.shadiwaley.server.rishtapipeline.dto.request;

import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class UpdateRishtaPipelineStageRequest {

    @NotNull
    private ProposalStatus status;

    private String note;

    private Instant nextFollowUpAt;

    private Boolean recipientWaliAuthorizationConfirmed;
    private String recipientGuardianName;
    private ParentRelation recipientGuardianRelation;
    private String recipientAuthorizationSource;
    private String recipientEvidenceReference;
    private String recipientConsentScope;
    private boolean superAdminOverrideLock;
    private String lockOverrideReason;
}