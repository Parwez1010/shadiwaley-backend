package com.shadiwaley.server.availability.infrastructure.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.util.UUID;

/**
 * Single authoritative read-only projection of profile unavailability backed by V79
 * {@code profile_unavailable_status}, combining active/permanent confirmation locks
 * and unclosed ACCEPTED proposals / rishta requests (even before lock backfill).
 */
@Getter
@Entity
@Immutable
@Table(name = "profile_unavailable_status")
public class ProfileUnavailableStatusView {

    @Id
    @Column(name = "entry_key", length = 160)
    private String entryKey;

    @Column(name = "profile_id", nullable = false)
    private UUID profileId;

    @Column(name = "proposal_id")
    private UUID proposalId;

    @Column(name = "rishta_request_id")
    private UUID rishtaRequestId;

    @Column(name = "source_kind", nullable = false, length = 40)
    private String sourceKind;
}
