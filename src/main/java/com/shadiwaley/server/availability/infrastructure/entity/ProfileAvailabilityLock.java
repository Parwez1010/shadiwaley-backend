package com.shadiwaley.server.availability.infrastructure.entity;

import com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "profile_availability_lock")
public class ProfileAvailabilityLock {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private UserProfile profile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposal_id", nullable = false)
    private Proposal proposal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProfileAvailabilityLockState state;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "locked_at", nullable = false)
    private Instant lockedAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    @Column(name = "override_reason", length = 500)
    private String overrideReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "created_by_actor_type", length = 20)
    private LifecycleActorType createdByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_employee_id")
    private EmployeeAccount createdByEmployee;

    @Enumerated(EnumType.STRING)
    @Column(name = "released_by_actor_type", length = 20)
    private LifecycleActorType releasedByActorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "released_by_employee_id")
    private EmployeeAccount releasedByEmployee;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID();
        if (lockedAt == null) lockedAt = now;
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
