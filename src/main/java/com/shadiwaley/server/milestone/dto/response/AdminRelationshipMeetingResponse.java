package com.shadiwaley.server.milestone.dto.response;

import com.shadiwaley.server.milestone.domain.MeetingOutcome;
import com.shadiwaley.server.milestone.domain.MeetingStatus;
import com.shadiwaley.server.milestone.domain.MeetingType;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class AdminRelationshipMeetingResponse {

    private UUID id;
    private String businessId;
    private UUID proposalId;
    private Integer roundNumber;
    private MeetingType meetingType;
    private MeetingStatus status;
    private Instant scheduledAt;
    private String timezone;
    private String locationOrInstructions;
    private LifecycleActorType proposedByActorType;
    private UUID proposedByProfileId;
    private boolean fromConfirmed;
    private Instant fromConfirmedAt;
    private LifecycleActorType fromConfirmedActorType;
    private String fromAuthorizationBusinessId;
    private boolean toConfirmed;
    private Instant toConfirmedAt;
    private LifecycleActorType toConfirmedActorType;
    private String toAuthorizationBusinessId;
    private String customerSummaryNotes;
    private String crmCoordinationNotes;
    private MeetingOutcome outcome;
    private String outcomeNotes;
    private UUID rescheduledFromMeetingId;
    private String cancelReason;
    private Instant completedAt;
    private Instant cancelledAt;
    private Instant createdAt;
    private Instant updatedAt;
}
