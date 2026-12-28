package com.shadiwaley.server.crm.recommendation.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class PrivacySafeCandidateCardData {
    private UUID candidateProfileId;
    private String displayId;
    private String candidateFirstName;
    private Integer age;
    private Integer heightCm;
    private String district;
    private String state;
    private String maslak;
    private String caste;
    private String education;
    private String professionType;
    private String professionTitle;
    private Integer monthlyIncome;
    private String familyType;
    private String maritalStatus;

    // Photo consent and eligibility
    private boolean photoAuthorized;
    private String photoOmissionReason;
    private UUID profilePhotoMediaId;
    private String photoStorageKey;
}

