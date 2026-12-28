package com.shadiwaley.server.crm.recommendation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmManualSendRequest {

    @NotNull(message = "shareAttemptId is required")
    private UUID shareAttemptId;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;

    @Size(max = 1000, message = "internalNotes must not exceed 1000 characters")
    private String internalNotes;

    private String confirmedMessageSnapshot;
}

