package com.shadiwaley.server.milestone.dto.response;

import com.shadiwaley.server.milestone.domain.MeetingOutcome;
import com.shadiwaley.server.milestone.domain.MeetingStatus;
import com.shadiwaley.server.milestone.domain.MeetingType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class CustomerRelationshipMeetingResponse {

    private UUID id;
    private String businessId;
    private Integer roundNumber;
    private MeetingType meetingType;
    private MeetingStatus status;
    private Instant scheduledAt;
    private String timezone;
    private String locationOrInstructions;
    private String proposedByLabel;
    private boolean yourFamilyConfirmed;
    private Instant yourFamilyConfirmedAt;
    private boolean partnerFamilyConfirmed;
    private Instant partnerFamilyConfirmedAt;
    private String customerSummaryNotes;
    private MeetingOutcome outcome;
    private String outcomeNotes;
    private String cancelReason;
    private Instant completedAt;
    private Instant cancelledAt;
    private Instant createdAt;
}
