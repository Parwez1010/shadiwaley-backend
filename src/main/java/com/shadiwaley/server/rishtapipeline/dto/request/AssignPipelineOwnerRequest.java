package com.shadiwaley.server.rishtapipeline.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AssignPipelineOwnerRequest {

    /**
     * Target employee UUID to assign. CRM_AGENT callers may omit this to claim an unassigned proposal for themselves.
     */
    private UUID assignedEmployeeId;

    @Size(max = 500, message = "Note cannot exceed 500 characters")
    private String note;
}
