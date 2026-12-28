package com.shadiwaley.server.fastmatch.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class FastMatchFamilyOptionResponse {
    private UUID crmCaseId;
    private String crmCaseBusinessId;
    private UUID profileId;
    private String profileDisplayId;
    private UUID userId;
    private String candidateName;
    private String side;
    private Integer age;
    private String district;
    private String state;
    private String maslak;
    private String education;
    private String caseStage;
    private String caseStatus;
    private UUID assignedEmployeeId;
    private String assignedEmployeeName;
    private boolean lockedInConfirmedRishta;
    private long shortlistCount;
}
