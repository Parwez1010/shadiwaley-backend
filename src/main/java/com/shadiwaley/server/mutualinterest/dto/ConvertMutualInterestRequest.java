package com.shadiwaley.server.mutualinterest.dto;

import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ConvertMutualInterestRequest {
    private ProposalDispatchChannel dispatchChannel;
    private String note;
    private boolean shareProfilePhoto;
    private String idempotencyKey;
}
