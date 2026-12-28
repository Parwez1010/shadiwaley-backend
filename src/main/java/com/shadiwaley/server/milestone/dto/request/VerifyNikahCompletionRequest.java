package com.shadiwaley.server.milestone.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VerifyNikahCompletionRequest {

    @NotNull
    private Boolean approved;

    @Size(max = 60)
    private String verificationMethod;

    @Size(max = 255)
    private String verificationReference;

    @Size(max = 255)
    private String counterpartyConfirmationEvidenceRef;

    @Size(max = 1000)
    private String notes;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
