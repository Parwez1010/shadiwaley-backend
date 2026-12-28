package com.shadiwaley.server.rishtapipeline.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LegacyCaseBackfillRequest {

    /** Defaults to true so accidental calls report a dry-run preview instead of mutating data. */
    private boolean dryRun = true;

    /** Whether newly created or unowned primary cases should also run district/language/load auto-assignment. */
    private boolean autoAssign = true;

    @Min(1)
    @Max(2000)
    private int limit = 500;
}
