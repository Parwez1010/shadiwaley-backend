package com.shadiwaley.server.fastmatch.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class ToggleShortlistRequest {

    @NotNull(message = "customerProfileId is required")
    private UUID customerProfileId;

    @NotNull(message = "candidateProfileId is required")
    private UUID candidateProfileId;

    private UUID crmCaseId;

    @Size(max = 500, message = "note must not exceed 500 characters")
    private String note;
}
