package com.shadiwaley.server.milestone.infrastructure.repository;

import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RelationshipMilestoneStateRepository extends JpaRepository<RelationshipMilestoneState, UUID> {

    Optional<RelationshipMilestoneState> findByProposalId(UUID proposalId);

    List<RelationshipMilestoneState> findByProposalIdIn(Collection<UUID> proposalIds);
}
