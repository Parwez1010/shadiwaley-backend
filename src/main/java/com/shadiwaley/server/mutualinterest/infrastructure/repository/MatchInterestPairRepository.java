package com.shadiwaley.server.mutualinterest.infrastructure.repository;

import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MatchInterestPairRepository extends JpaRepository<MatchInterestPair, UUID> {

    Optional<MatchInterestPair> findByPairKey(String pairKey);

    @Query("""
            SELECT p FROM MatchInterestPair p
            LEFT JOIN FETCH p.profileA pa
            LEFT JOIN FETCH pa.userAccount
            LEFT JOIN FETCH p.profileB pb
            LEFT JOIN FETCH pb.userAccount
            LEFT JOIN FETCH p.sideAAuthorization
            LEFT JOIN FETCH p.sideBAuthorization
            LEFT JOIN FETCH p.recAToB
            LEFT JOIN FETCH p.recBToA
            LEFT JOIN FETCH p.formalProposal
            LEFT JOIN FETCH p.formalRishtaRequest
            WHERE p.pairKey = :pairKey
            """)
    Optional<MatchInterestPair> findByPairKeyWithDetails(@Param("pairKey") String pairKey);

    @Query("""
            SELECT p FROM MatchInterestPair p
            LEFT JOIN FETCH p.profileA pa
            LEFT JOIN FETCH pa.userAccount
            LEFT JOIN FETCH p.profileB pb
            LEFT JOIN FETCH pb.userAccount
            LEFT JOIN FETCH p.sideAAuthorization
            LEFT JOIN FETCH p.sideBAuthorization
            LEFT JOIN FETCH p.recAToB
            LEFT JOIN FETCH p.recBToA
            LEFT JOIN FETCH p.formalProposal
            LEFT JOIN FETCH p.formalRishtaRequest
            WHERE p.id = :id
            """)
    Optional<MatchInterestPair> findByIdWithDetails(@Param("id") UUID id);

    List<MatchInterestPair> findByPairKeyIn(Collection<String> pairKeys);

    @Query("""
            SELECT p FROM MatchInterestPair p
            LEFT JOIN FETCH p.profileA pa
            LEFT JOIN FETCH pa.userAccount
            LEFT JOIN FETCH p.profileB pb
            LEFT JOIN FETCH pb.userAccount
            WHERE (p.profileA.id = :profileId OR p.profileB.id = :profileId)
              AND (:state IS NULL OR p.mutualState = :state)
            ORDER BY p.lastEvaluatedAt DESC
            """)
    Page<MatchInterestPair> findByProfileInvolvement(
            @Param("profileId") UUID profileId,
            @Param("state") MutualInterestState state,
            Pageable pageable
    );

    Optional<MatchInterestPair> findByFormalProposalId(UUID proposalId);

    Optional<MatchInterestPair> findByFormalRishtaRequestId(UUID rishtaRequestId);
}
