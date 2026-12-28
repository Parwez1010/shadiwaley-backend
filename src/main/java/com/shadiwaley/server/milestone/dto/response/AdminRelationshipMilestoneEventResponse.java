package com.shadiwaley.server.milestone.dto.response;

import com.shadiwaley.server.milestone.domain.MilestoneCategory;
import com.shadiwaley.server.milestone.domain.MilestoneEventType;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class AdminRelationshipMilestoneEventResponse {

    private UUID id;
    private String businessId;
    private UUID meetingId;
    private String meetingBusinessId;
    private MilestoneCategory category;
    private MilestoneEventType eventType;
    private LifecycleActorType actorType;
    private UUID actorUserId;
    private UUID actorEmployeeId;
    private UUID actorProfileId;
    private String actorDisplayName;
    private String previousState;
    private String newState;
    private Instant eventDate;
    private String timezone;
    private String notes;
    private String internalCrmNotes;
    private String consentAuthorizationBusinessId;
    private Instant createdAt;
}
