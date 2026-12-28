package com.shadiwaley.server.milestone.dto.request;

import com.shadiwaley.server.milestone.domain.MeetingOutcome;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CompleteMeetingRequest {

    @NotNull
    private MeetingOutcome outcome;

    @Size(max = 1000)
    private String outcomeNotes;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
