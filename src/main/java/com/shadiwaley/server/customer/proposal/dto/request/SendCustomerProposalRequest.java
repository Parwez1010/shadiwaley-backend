package com.shadiwaley.server.customer.proposal.dto.request;

import com.shadiwaley.server.parent.domain.ParentRelation;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class SendCustomerProposalRequest {

    @NotNull
    private UUID targetProfileId;

    private String note;

    private Boolean waliAuthorizationConfirmed;
    private Boolean guardianConfirmed;
    private String guardianName;
    private ParentRelation guardianRelation;
}