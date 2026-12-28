package com.shadiwaley.server.milestone.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CloseRelationshipBrokenRequest {

    @Size(max = 60)
    private String brokenCategory;

    @Size(max = 500)
    private String reason;

    @Size(max = 2000)
    private String internalCrmNotes;

    @Size(max = 120)
    private String idempotencyKey;
}
