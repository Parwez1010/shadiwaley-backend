package com.shadiwaley.server.milestone.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
public class PostponeNikahRequest {

    private Instant newProposedDate;

    @Size(max = 64)
    private String timezone;

    @Size(max = 500)
    private String venueOrInstructions;

    @Size(max = 500)
    private String reason;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
