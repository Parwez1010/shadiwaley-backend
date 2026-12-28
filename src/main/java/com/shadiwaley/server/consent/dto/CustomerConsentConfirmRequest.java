package com.shadiwaley.server.consent.dto;

import com.shadiwaley.server.parent.domain.ParentRelation;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class CustomerConsentConfirmRequest {
    private UUID targetProfileId;
    private boolean waliAuthorizationConfirmed = true;
    private boolean guardianConfirmed;
    private String guardianName;
    private ParentRelation guardianRelation;
    private String consentScope;
    private String idempotencyKey;
}
