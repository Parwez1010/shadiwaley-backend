package com.shadiwaley.server.consent.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class WithdrawConsentRequest {
    private UUID authorizingProfileId;
    private UUID counterpartyProfileId;
    private UUID authorizationId;
    private String reason;
    private String authorizationSource;
    private String evidenceReference;
}
