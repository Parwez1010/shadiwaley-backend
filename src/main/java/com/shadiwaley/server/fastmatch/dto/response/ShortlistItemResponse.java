package com.shadiwaley.server.fastmatch.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class ShortlistItemResponse {
    private UUID shortlistId;
    private UUID customerProfileId;
    private String customerDisplayId;
    private String customerName;
    private UUID candidateProfileId;
    private String candidateDisplayId;
    private String candidateName;
    private Integer candidateAge;
    private String candidateDistrict;
    private String candidateMaslak;
    private String candidateEducation;
    private UUID crmCaseId;
    private String crmCaseBusinessId;
    private String lifecyclePhase;
    private String status;
    private Integer matchScore;
    private String whyThisMatch;
    private String note;
    private String addedByName;
    private Instant createdAt;
    private Instant updatedAt;
    private UUID recommendationId;
    private int shareCount;
    private String mutualState;
    private String mutualStateLabel;
    private boolean customerWaliAuthorized;
    private boolean candidateWaliAuthorized;
    private boolean photoShareAllowed;
    private String photoBlockedReason;
}
