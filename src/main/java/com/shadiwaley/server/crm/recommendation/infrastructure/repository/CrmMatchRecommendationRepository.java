package com.shadiwaley.server.crm.recommendation.infrastructure.repository;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CrmMatchRecommendationRepository extends JpaRepository<CrmMatchRecommendation, UUID>, JpaSpecificationExecutor<CrmMatchRecommendation> {

    @Query(value = "SELECT id FROM crm_match_recommendation WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<UUID> lockForShareConfirmation(UUID id);

    Optional<CrmMatchRecommendation> findByBusinessId(String businessId);

    Optional<CrmMatchRecommendation> findByBusinessIdIgnoreCase(String businessId);

    Optional<CrmMatchRecommendation> findByCustomerProfileIdAndCandidateProfileId(
            UUID customerProfileId,
            UUID candidateProfileId
    );

    @Query("""
        SELECT r FROM CrmMatchRecommendation r
        JOIN FETCH r.customerProfile cust
        JOIN FETCH r.candidateProfile cand
        LEFT JOIN FETCH r.crmCase c
        LEFT JOIN FETCH r.assignedEmployee emp
        WHERE r.id = :id
    """)
    Optional<CrmMatchRecommendation> findByIdWithProfiles(@Param("id") UUID id);

    @Query("""
        SELECT r FROM CrmMatchRecommendation r
        JOIN FETCH r.customerProfile cust
        JOIN FETCH r.candidateProfile cand
        LEFT JOIN FETCH r.crmCase c
        LEFT JOIN FETCH r.assignedEmployee emp
        WHERE r.customerProfile.id = :customerProfileId
          AND r.candidateProfile.id = :candidateProfileId
    """)
    Optional<CrmMatchRecommendation> findByCustomerProfileIdAndCandidateProfileIdWithProfiles(
            @Param("customerProfileId") UUID customerProfileId,
            @Param("candidateProfileId") UUID candidateProfileId
    );

    Page<CrmMatchRecommendation> findByCustomerProfileIdOrderByLatestActivityAtDesc(
            UUID customerProfileId,
            Pageable pageable
    );

    @Query(value = """
        SELECT r FROM CrmMatchRecommendation r
        JOIN FETCH r.candidateProfile cp
        LEFT JOIN FETCH r.assignedEmployee ae
        LEFT JOIN FETCH r.crmCase cc
        WHERE r.customerProfile.id = :customerProfileId
        ORDER BY r.latestActivityAt DESC
    """, countQuery = """
        SELECT count(r) FROM CrmMatchRecommendation r
        WHERE r.customerProfile.id = :customerProfileId
    """)
    Page<CrmMatchRecommendation> findByCustomerProfileIdWithDetails(
            @Param("customerProfileId") UUID customerProfileId,
            Pageable pageable
    );

    @Query(value = """
        SELECT r FROM CrmMatchRecommendation r
        JOIN FETCH r.candidateProfile cp
        LEFT JOIN FETCH r.assignedEmployee ae
        LEFT JOIN FETCH r.crmCase cc
        WHERE r.customerProfile.id = :customerProfileId
          AND r.currentStatus = :status
        ORDER BY r.latestActivityAt DESC
    """, countQuery = """
        SELECT count(r) FROM CrmMatchRecommendation r
        WHERE r.customerProfile.id = :customerProfileId
          AND r.currentStatus = :status
    """)
    Page<CrmMatchRecommendation> findByCustomerProfileIdAndCurrentStatusWithDetails(
            @Param("customerProfileId") UUID customerProfileId,
            @Param("status") RecommendationStatus status,
            Pageable pageable
    );

    Page<CrmMatchRecommendation> findByCrmCaseIdOrderByLatestActivityAtDesc(
            UUID crmCaseId,
            Pageable pageable
    );

    @Query("""
        SELECT r FROM CrmMatchRecommendation r
        WHERE r.customerProfile.id = :customerProfileId
          AND r.candidateProfile.id IN :candidateProfileIds
    """)
    List<CrmMatchRecommendation> findByCustomerProfileIdAndCandidateProfileIdIn(
            @Param("customerProfileId") UUID customerProfileId,
            @Param("candidateProfileIds") Collection<UUID> candidateProfileIds
    );

    boolean existsByCustomerProfileIdAndCandidateProfileId(
            UUID customerProfileId,
            UUID candidateProfileId
    );

    long countByCustomerProfileIdAndCurrentStatus(
            UUID customerProfileId,
            RecommendationStatus currentStatus
    );

    @Modifying
    @Query("""
        UPDATE CrmMatchRecommendation r
        SET r.shareCount = r.shareCount + 1,
            r.lastSharedAt = :sharedAt,
            r.latestActivityAt = :sharedAt,
            r.updatedAt = :sharedAt,
            r.version = r.version + 1
        WHERE r.id = :id
          AND r.version = :expectedVersion
    """)
    int incrementShareCountAtomic(
            @Param("id") UUID id,
            @Param("expectedVersion") Long expectedVersion,
            @Param("sharedAt") Instant sharedAt
    );
}
