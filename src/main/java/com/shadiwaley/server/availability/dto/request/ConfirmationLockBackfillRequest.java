package com.shadiwaley.server.availability.dto.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ConfirmationLockBackfillRequest {

    /**
     * Defaults to true so admins always inspect conflicts and counts before applying changes.
     */
    private boolean dryRun = true;

    /**
     * Must be explicitly confirmed in a follow-up apply call to bulk-pause conflicting ACTIVE proposals.
     */
    private boolean pauseConflictingActives = false;
}
