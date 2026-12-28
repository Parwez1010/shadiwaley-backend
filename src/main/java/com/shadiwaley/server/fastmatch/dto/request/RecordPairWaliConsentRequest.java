package com.shadiwaley.server.fastmatch.dto.request;

import com.shadiwaley.server.parent.domain.ParentRelation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
public class RecordPairWaliConsentRequest {

    @NotNull(message = "authorizingProfileId is required")
    private UUID authorizingProfileId;

    @NotNull(message = "counterpartyProfileId is required")
    private UUID counterpartyProfileId;

    private UUID recommendationId;

    @NotNull(message = "waliAuthorizationConfirmed is required")
    private Boolean waliAuthorizationConfirmed;

    @NotBlank(message = "guardianName is required")
    @Size(min = 2, max = 150, message = "guardianName must be between 2 and 150 characters")
    private String guardianName;

    @NotNull(message = "guardianRelation is required")
    private ParentRelation guardianRelation;

    @NotBlank(message = "authorizationSource is required")
    private String authorizationSource;

    @NotBlank(message = "evidenceReference is required")
    @Size(min = 4, max = 255, message = "evidenceReference must be between 4 and 255 characters")
    private String evidenceReference;

    @NotNull(message = "authorizedAt date/timestamp is required")
    private Instant authorizedAt;

    @Size(max = 120, message = "consentScope must not exceed 120 characters")
    private String consentScope;
}
