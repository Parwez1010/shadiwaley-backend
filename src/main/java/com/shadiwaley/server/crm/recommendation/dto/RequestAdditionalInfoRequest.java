package com.shadiwaley.server.crm.recommendation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestAdditionalInfoRequest {

    @NotBlank(message = "requestedInformation is required")
    @Size(max = 1000, message = "requestedInformation must not exceed 1000 characters")
    private String requestedInformation;

    @Size(max = 1000, message = "internalNotes must not exceed 1000 characters")
    private String internalNotes;

    @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
    private String idempotencyKey;
}

