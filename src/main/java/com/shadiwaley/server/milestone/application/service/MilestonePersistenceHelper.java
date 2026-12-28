package com.shadiwaley.server.milestone.application.service;

import com.shadiwaley.server.milestone.domain.DiscussionState;
import com.shadiwaley.server.milestone.domain.EngagementState;
import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.NikahVerificationStatus;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.milestone.infrastructure.repository.RelationshipMilestoneStateRepository;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MilestonePersistenceHelper {

    private final RelationshipMilestoneStateRepository stateRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public RelationshipMilestoneState getOrCreateStateRequiresNew(Proposal proposal) {
        return stateRepository.findByProposalId(proposal.getId())
                .orElseGet(() -> {
                    RelationshipMilestoneState created = new RelationshipMilestoneState();
                    created.setProposal(proposal);
                    created.setDiscussionState(DiscussionState.NOT_STARTED);
                    created.setMeetingState("NONE");
                    created.setEngagementState(EngagementState.NONE);
                    created.setEngagementTimezone("Asia/Kolkata");
                    created.setNikahState(NikahState.NONE);
                    created.setNikahTimezone("Asia/Kolkata");
                    created.setNikahVerificationStatus(NikahVerificationStatus.NOT_REPORTED);
                    created.setRelationshipOutcome(RelationshipOutcome.ACTIVE);
                    try {
                        return stateRepository.saveAndFlush(created);
                    } catch (DataIntegrityViolationException ex) {
                        return stateRepository.findByProposalId(proposal.getId())
                                .orElseThrow(() -> ex);
                    }
                });
    }
}
