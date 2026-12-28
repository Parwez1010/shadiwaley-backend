package com.shadiwaley.server.rishtapipeline.infrastructure.repository;

import com.shadiwaley.server.rishtapipeline.infrastructure.entity.ProposalLifecyclePhaseView;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProposalLifecyclePhaseRepository extends JpaRepository<ProposalLifecyclePhaseView, UUID> {

    Optional<ProposalLifecyclePhaseView> findByProposalId(UUID proposalId);

    List<ProposalLifecyclePhaseView> findByProposalIdIn(Collection<UUID> proposalIds);

    @Query(value = """
            SELECT p.id
            FROM proposal p
            LEFT JOIN proposal_lifecycle_phase plp ON plp.proposal_id = p.id
            GROUP BY p.id
            HAVING COUNT(plp.proposal_id) <> 1
               OR MAX(plp.lifecycle_phase) NOT IN ('ACTIVE', 'CONFIRMED', 'CLOSED')
            """, nativeQuery = true)
    List<UUID> findProposalIdsWithInvalidLifecyclePhaseMapping();
}
