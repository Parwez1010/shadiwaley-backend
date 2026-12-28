package com.shadiwaley.server.rishtapipeline.application.service;

import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RishtaPipelineStageResolver {

    public RishtaPipelineStage resolve(ProposalStatus status) {
        if (status == null) {
            return RishtaPipelineStage.SENT;
        }

        return switch (status) {
            case SENT -> RishtaPipelineStage.SENT;
            case VIEWED -> RishtaPipelineStage.VIEWED;
            case INTERESTED -> RishtaPipelineStage.INTERESTED;
            case SHORTLISTED, MEETING_DISCUSSION -> RishtaPipelineStage.DISCUSSION;
            case ACCEPTED -> RishtaPipelineStage.ACCEPTED;
            case NOT_INTERESTED -> RishtaPipelineStage.NOT_INTERESTED;
            case REJECTED -> RishtaPipelineStage.REJECTED;
            case CANCELLED, EXPIRED -> RishtaPipelineStage.CLOSED;
        };
    }

    public List<ProposalStatus> toProposalStatuses(RishtaPipelineStage stage) {
        if (stage == null) {
            return List.of();
        }
        return switch (stage) {
            case SENT -> List.of(ProposalStatus.SENT);
            case VIEWED -> List.of(ProposalStatus.VIEWED);
            case INTERESTED -> List.of(ProposalStatus.INTERESTED);
            case DISCUSSION -> List.of(ProposalStatus.SHORTLISTED, ProposalStatus.MEETING_DISCUSSION);
            case ACCEPTED -> List.of(ProposalStatus.ACCEPTED);
            case NOT_INTERESTED -> List.of(ProposalStatus.NOT_INTERESTED);
            case REJECTED -> List.of(ProposalStatus.REJECTED);
            case CLOSED -> List.of(ProposalStatus.CANCELLED, ProposalStatus.EXPIRED);
        };
    }

    public String label(RishtaPipelineStage stage) {
        if (stage == null) {
            return "Sent";
        }

        return switch (stage) {
            case SENT -> "Sent";
            case VIEWED -> "Viewed";
            case INTERESTED -> "Interested";
            case DISCUSSION -> "Proposal Talk (Pre-Accept)";
            case ACCEPTED -> "Accepted";
            case NOT_INTERESTED -> "Not Interested";
            case REJECTED -> "Rejected";
            case CLOSED -> "Closed";
        };
    }
}