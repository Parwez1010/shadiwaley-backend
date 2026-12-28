package com.shadiwaley.server.milestone.dto.request;

import com.shadiwaley.server.milestone.domain.DiscussionState;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateDiscussionRequest {

    @NotNull
    private DiscussionState discussionState;

    @Size(max = 1000)
    private String notes;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
