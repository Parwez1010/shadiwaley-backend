package com.shadiwaley.server.milestone.dto.request;

import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CorrectOutcomeRequest {

    @NotNull
    private RelationshipOutcome targetOutcome;

    private NikahState targetNikahState;

    @NotBlank
    @Size(min = 10, max = 500)
    private String correctionReason;

    @NotBlank
    @Size(max = 255)
    private String approvalReference;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
