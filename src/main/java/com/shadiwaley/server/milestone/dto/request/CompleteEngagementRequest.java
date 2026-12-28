package com.shadiwaley.server.milestone.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class CompleteEngagementRequest {

    private Instant completedAt;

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

    @Size(max = 1000)
    private String notes;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
