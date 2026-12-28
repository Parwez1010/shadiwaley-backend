package com.shadiwaley.server.autopilot.dto.request;

import com.shadiwaley.server.autopilot.domain.AutopilotResponseStatus;
import com.shadiwaley.server.parent.domain.ParentRelation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class RecordDispatchResponseRequest {

    @NotNull
    private AutopilotResponseStatus responseStatus;

    private String note;

    private Instant nextFollowUpAt;

    private Long expectedVersion;

    /**
     * When a dispatch item has no linked Proposal (createProposals=false) and the
     * family responds INTERESTED or ACCEPTED, set true to create the formal proposal
     * via ProposalDispatchService before applying the ProposalLifecycleService transition.
     */
    private Boolean createProposalFirst;

    // Structured Recipient Wali Authorization fields (required when recording ACCEPTED)
    private Boolean recipientWaliAuthorizationConfirmed;

    @Size(max = 150)
    private String recipientGuardianName;

    private ParentRelation recipientGuardianRelation;

    @Size(max = 60)
    private String recipientAuthorizationSource;

    @Size(max = 255)
    private String recipientEvidenceReference;

    @Size(max = 100)
    private String recipientConsentScope;

    private Instant recipientAuthorizedAt;

    // Optional Initiating Wali Authorization fields when creating a formal proposal on the fly
    private Boolean initiatingWaliAuthorizationConfirmed;

    @Size(max = 150)
    private String initiatingGuardianName;

    private ParentRelation initiatingGuardianRelation;

    @Size(max = 60)
    private String initiatingAuthorizationSource;

    @Size(max = 255)
    private String initiatingEvidenceReference;

    private Instant initiatingAuthorizedAt;
}