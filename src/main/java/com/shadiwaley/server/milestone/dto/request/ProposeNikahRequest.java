package com.shadiwaley.server.milestone.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class ProposeNikahRequest {

    @NotNull
    private Instant proposedDate;

    @Size(max = 64)
    private String timezone;

    @Size(max = 500)
    private String venueOrInstructions;

    @Size(max = 1000)
    private String notes;

    @Size(max = 2000)
    private String internalCrmNotes;

    private Boolean confirmForProposingSide;
    private Boolean confirmFromFamily;
    private Boolean confirmToFamily;

    private Boolean waliAuthorizationConfirmed;
    private Boolean guardianConfirmed;

    @Size(max = 120)
    private String guardianName;

    @Size(max = 40)
    private String guardianRelation;

    @Size(max = 60)
    private String fromAuthorizationSource;

    @Size(max = 255)
    private String fromEvidenceReference;

    @Size(max = 60)
    private String toAuthorizationSource;

    @Size(max = 255)
    private String toEvidenceReference;

    @Size(max = 120)
    private String idempotencyKey;
}
