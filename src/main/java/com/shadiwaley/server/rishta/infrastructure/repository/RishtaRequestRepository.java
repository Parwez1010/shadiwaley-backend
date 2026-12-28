package com.shadiwaley.server.rishta.infrastructure.repository;

import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RishtaRequestRepository extends JpaRepository<RishtaRequest, UUID> {

    Optional<RishtaRequest> findByBusinessId(String businessId);

    Optional<RishtaRequest> findByBusinessIdIgnoreCase(String businessId);

    /*
     * Backward-compatible methods used by existing services.
     * Explicit JPQL is safer because senderUser/receiverUser are entity relations,
     * not direct UUID columns.
     */

    @Query("""
        select r
        from RishtaRequest r
        where r.senderUser.id = :senderUserId
        order by r.createdAt desc
    """)
    List<RishtaRequest> findBySenderUserIdOrderByCreatedAtDesc(
            @Param("senderUserId") UUID senderUserId
    );

    @Query("""
        select r
        from RishtaRequest r
        where r.receiverUser.id = :receiverUserId
        order by r.createdAt desc
    """)
    List<RishtaRequest> findByReceiverUserIdOrderByCreatedAtDesc(
            @Param("receiverUserId") UUID receiverUserId
    );

    @Query("""
        select r
        from RishtaRequest r
        where r.senderUser.id = :senderUserId
    """)
    List<RishtaRequest> findBySenderUserId(
            @Param("senderUserId") UUID senderUserId
    );

    @Query("""
        select r
        from RishtaRequest r
        where r.senderUser.id = :senderUserId
          and r.receiverUser.id = :receiverUserId
          and r.status in :statuses
    """)
    Optional<RishtaRequest> findBySenderUserIdAndReceiverUserIdAndStatusIn(
            @Param("senderUserId") UUID senderUserId,
            @Param("receiverUserId") UUID receiverUserId,
            @Param("statuses") List<RishtaRequestStatus> statuses
    );

    @Query("""
        select count(r) > 0
        from RishtaRequest r
        where r.senderUser.id = :senderUserId
          and r.receiverUser.id = :receiverUserId
          and r.status = :status
    """)
    boolean existsBySenderUserIdAndReceiverUserIdAndStatus(
            @Param("senderUserId") UUID senderUserId,
            @Param("receiverUserId") UUID receiverUserId,
            @Param("status") RishtaRequestStatus status
    );

    long countByStatus(RishtaRequestStatus status);

    long countBySenderUserId(UUID userId);

    long countByReceiverUserId(UUID userId);

    List<RishtaRequest> findByStatusAndExpiresAtBefore(
            RishtaRequestStatus status,
            Instant now
    );

    /*
     * Optimized fetch-join methods for customer proposal APIs.
     * These avoid LazyInitializationException and N+1 queries.
     */

    @Query("""
        select distinct r
        from RishtaRequest r
        left join fetch r.senderUser
        left join fetch r.receiverUser
        left join fetch r.senderProfile
        left join fetch r.receiverProfile
        where r.senderUser.id = :senderUserId
        order by r.createdAt desc
    """)
    List<RishtaRequest> findSentWithDetails(
            @Param("senderUserId") UUID senderUserId
    );

    @Query("""
        select distinct r
        from RishtaRequest r
        left join fetch r.senderUser
        left join fetch r.receiverUser
        left join fetch r.senderProfile
        left join fetch r.receiverProfile
        where r.receiverUser.id = :receiverUserId
        order by r.createdAt desc
    """)
    List<RishtaRequest> findReceivedWithDetails(
            @Param("receiverUserId") UUID receiverUserId
    );

    @Query("""
        select distinct r
        from RishtaRequest r
        left join fetch r.senderUser
        left join fetch r.receiverUser
        left join fetch r.senderProfile
        left join fetch r.receiverProfile
        where r.senderUser.id = :senderUserId
          and (:status is null or r.status = :status)
        order by r.createdAt desc
    """)
    List<RishtaRequest> findSentWithDetailsAndOptionalStatus(
            @Param("senderUserId") UUID senderUserId,
            @Param("status") RishtaRequestStatus status
    );

    @Query("""
        select distinct r
        from RishtaRequest r
        left join fetch r.senderUser
        left join fetch r.receiverUser
        left join fetch r.senderProfile
        left join fetch r.receiverProfile
        where r.receiverUser.id = :receiverUserId
          and (:status is null or r.status = :status)
        order by r.createdAt desc
    """)
    List<RishtaRequest> findReceivedWithDetailsAndOptionalStatus(
            @Param("receiverUserId") UUID receiverUserId,
            @Param("status") RishtaRequestStatus status
    );

    @Query("""
        select distinct r
        from RishtaRequest r
        left join fetch r.senderUser
        left join fetch r.receiverUser
        left join fetch r.senderProfile
        left join fetch r.receiverProfile
        where r.id = :requestId
    """)
    Optional<RishtaRequest> findByIdWithDetails(
            @Param("requestId") UUID requestId
    );

    @Query("""
        select count(r) > 0
        from RishtaRequest r
        where r.status in :statuses
          and (
              (r.senderProfile.id = :p1 and r.receiverProfile.id = :p2)
              or (r.senderProfile.id = :p2 and r.receiverProfile.id = :p1)
          )
    """)
    boolean existsActiveByProfilePair(
            @Param("p1") UUID profileId1,
            @Param("p2") UUID profileId2,
            @Param("statuses") Collection<RishtaRequestStatus> statuses
    );

    @Query("""
        select distinct r
        from RishtaRequest r
        join fetch r.senderProfile sp
        join fetch r.receiverProfile rp
        where r.status = com.shadiwaley.server.rishta.domain.RishtaRequestStatus.PENDING
          and r.paused = false
          and (sp.id in :profileIds or rp.id in :profileIds)
          and (:excludeRequestId is null or r.id <> :excludeRequestId)
    """)
    List<RishtaRequest> findUnpausedPendingRequestsForProfiles(
            @Param("excludeRequestId") UUID excludeRequestId,
            @Param("profileIds") Collection<UUID> profileIds
    );
}
