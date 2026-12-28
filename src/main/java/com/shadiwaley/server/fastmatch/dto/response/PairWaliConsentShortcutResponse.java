package com.shadiwaley.server.fastmatch.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class PairWaliConsentShortcutResponse {
    private UUID authorizationId;
    private String authorizationBusinessId;
    private UUID authorizingProfileId;
    private UUID counterpartyProfileId;
    private String verificationMode;
    private String evidenceSource;
    private String evidenceReference;
    private Instant authorizedAt;
    private boolean customerWaliAuthorized;
    private boolean candidateWaliAuthorized;
    private String mutualState;
    private String mutualStateLabel;
}
