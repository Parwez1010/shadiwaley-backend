package com.shadiwaley.server.customer.proposal.dto.request;

import com.shadiwaley.server.parent.domain.ParentRelation;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerProposalActionRequest {
    private String reason;
    private Boolean waliAuthorizationConfirmed;
    private Boolean guardianConfirmed;
    private String guardianName;
    private ParentRelation guardianRelation;
}
