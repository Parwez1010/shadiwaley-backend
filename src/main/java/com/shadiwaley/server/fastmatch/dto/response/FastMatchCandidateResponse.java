package com.shadiwaley.server.fastmatch.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class FastMatchCandidateResponse {
    private UUID profileId;
    private UUID userId;
    private String displayId;
    private String candidateName;
    private String parentName;
    private String parentPhone;
    private String side;
    private Integer age;
    private String district;
    private String state;
    private String caste;
    private String maslak;
    private String education;
    private String professionType;
    private String professionTitle;
    private String familyType;
    private String profileStatus;
    private boolean verified;
    private Integer completionPct;

    private int compatibilityScore;
    private String matchGrade;
    private String whyThisMatch;
    private List<String> reasons;

    private boolean shortlisted;
    private UUID shortlistId;
    private UUID recommendationId;
    private int shareCount;
    private String lastFeedbackStatus;

    private UUID mutualPairId;
    private String mutualPairBusinessId;
    private String mutualState;
    private String mutualStateLabel;
    private boolean customerWaliAuthorized;
    private boolean candidateWaliAuthorized;

    private boolean hasProfilePhoto;
    private boolean photoShareAllowed;
    private String photoBlockedReason;
}
