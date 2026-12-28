package com.shadiwaley.server.rishtapipeline.infrastructure.entity;

import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhase;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.util.UUID;

/**
 * Read-only JPA projection backed by the single authoritative database view
 * {@code proposal_lifecycle_phase}. Java mapping, filtering, summaries, and
 * reconciliation all consume this view instead of duplicating phase rules.
 */
@Getter
@Entity
@Immutable
@Table(name = "proposal_lifecycle_phase")
public class ProposalLifecyclePhaseView {

    @Id
    @Column(name = "proposal_id")
    private UUID proposalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_phase", nullable = false, length = 20)
    private RishtaLifecyclePhase lifecyclePhase;

    @Column(name = "paused", nullable = false)
    private boolean paused;
}
