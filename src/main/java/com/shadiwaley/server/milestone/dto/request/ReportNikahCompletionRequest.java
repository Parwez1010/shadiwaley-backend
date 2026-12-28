package com.shadiwaley.server.milestone.dto.request;

import com.shadiwaley.server.milestone.domain.RelationshipFamilySide;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class ReportNikahCompletionRequest {

    private Instant ceremonyCompletedAt;

    private RelationshipFamilySide familySide;

    private Boolean waliAuthorizationConfirmed;
    private Boolean guardianConfirmed;

    @Size(max = 120)
    private String guardianName;

    @Size(max = 40)
    private String guardianRelation;

    @Size(max = 60)
    private String reportSource;

    @Size(max = 255)
    private String reportReference;

    @Size(max = 1000)
    private String notes;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
