package com.shadiwaley.server.customer.proposal.dto.response;

import com.shadiwaley.server.media.dto.AuthorizedPhotoResponse;
import com.shadiwaley.server.milestone.dto.response.CustomerRelationshipMilestoneResponse;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class CustomerProposalDetailResponse {

    private CustomerProposalItemResponse proposal;

    private String fullProfileAvailableMessage;

    private List<CustomerProposalStatusHistoryItem> statusHistory;

    private List<AuthorizedPhotoResponse> authorizedPhotos;

    private CustomerRelationshipMilestoneResponse milestones;
}