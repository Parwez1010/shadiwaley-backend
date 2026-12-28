package com.shadiwaley.server.availability.infrastructure.repository;

import com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState;
import com.shadiwaley.server.availability.infrastructure.entity.ProfileAvailabilityLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ProfileAvailabilityLockRepository extends JpaRepository<ProfileAvailabilityLock, UUID> {

    @Query("""
            SELECT DISTINCT pal.proposal.id
            FROM ProfileAvailabilityLock pal
            WHERE pal.proposal.id IS NOT NULL
              AND pal.state IN (
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.ACTIVE,
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.PERMANENT
              )
            """)
    Set<UUID> findProposalIdsWithActiveOrPermanentLock();

    @Query("""
            SELECT COUNT(pal.id) > 0
            FROM ProfileAvailabilityLock pal
            WHERE pal.profile.id = :profileId
              AND pal.state IN (
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.ACTIVE,
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.PERMANENT
              )
            """)
    boolean existsActiveOrPermanentLock(@Param("profileId") UUID profileId);

    @Query("""
            SELECT pal
            FROM ProfileAvailabilityLock pal
            WHERE pal.profile.id IN :profileIds
              AND pal.state IN (
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.ACTIVE,
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.PERMANENT
              )
            """)
    List<ProfileAvailabilityLock> findActiveOrPermanentByProfileIds(@Param("profileIds") Collection<UUID> profileIds);

    @Query("""
            SELECT pal
            FROM ProfileAvailabilityLock pal
            WHERE pal.proposal.id = :proposalId
              AND pal.state IN (
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.ACTIVE,
                  com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState.PERMANENT
              )
            """)
    List<ProfileAvailabilityLock> findActiveOrPermanentByProposalId(@Param("proposalId") UUID proposalId);

    @Query("""
            SELECT pal
            FROM ProfileAvailabilityLock pal
            WHERE pal.proposal.id = :proposalId
              AND pal.state = :state
            """)
    List<ProfileAvailabilityLock> findByProposalIdAndState(
            @Param("proposalId") UUID proposalId,
            @Param("state") ProfileAvailabilityLockState state
    );
}
