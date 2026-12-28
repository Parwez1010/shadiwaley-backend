package com.shadiwaley.server.milestone.infrastructure.repository;

import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RelationshipMilestoneEventRepository extends JpaRepository<RelationshipMilestoneEvent, UUID> {

    List<RelationshipMilestoneEvent> findByProposalIdOrderByCreatedAtDesc(UUID proposalId);

    Optional<RelationshipMilestoneEvent> findByProposalIdAndIdempotencyKey(UUID proposalId, String idempotencyKey);
}
