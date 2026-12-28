package com.shadiwaley.server.milestone.dto.response;

import com.shadiwaley.server.milestone.domain.MilestoneCategory;
import com.shadiwaley.server.milestone.domain.MilestoneEventType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class CustomerRelationshipMilestoneEventResponse {

    private UUID id;
    private String businessId;
    private UUID meetingId;
    private String meetingBusinessId;
    private MilestoneCategory category;
    private MilestoneEventType eventType;
    private String actorLabel;
    private String previousState;
    private String newState;
    private Instant eventDate;
    private String timezone;
    private String notes;
    private Instant createdAt;
}
