package com.shadiwaley.server.customer.proposal.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class CustomerProposalStatusHistoryItem {
    private String status;
    private String label;
    private String actorRole;
    private Instant createdAt;
}
