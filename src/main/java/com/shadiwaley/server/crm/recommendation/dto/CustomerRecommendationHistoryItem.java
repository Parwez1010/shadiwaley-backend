package com.shadiwaley.server.crm.recommendation.dto;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerRecommendationHistoryItem {

    private UUID recommendationId;
    private String recommendationBusinessId;
    private UUID candidateProfileId;
    private String candidateDisplayId;
    private String candidateBusinessId;
    private String candidateFirstName;
    private Integer candidateAge;
    private Integer candidateHeightCm;
    private String candidateLocation;
    private String candidateEducation;
    private String candidateProfession;
    private RecommendationStatus currentStatus;
    private int shareCount;
    private Instant firstSharedAt;
    private Instant lastSharedAt;
    private Instant lastFeedbackAt;
    private UUID assignedEmployeeId;
    private String assignedEmployeeName;
    private UUID crmCaseId;
    private String crmCaseBusinessId;
    private Instant nextFollowUpAt;
    private boolean canReshare;
    private String reshareBlockReason;
}

