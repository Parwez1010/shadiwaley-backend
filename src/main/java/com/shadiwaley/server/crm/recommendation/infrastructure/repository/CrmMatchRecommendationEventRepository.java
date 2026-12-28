package com.shadiwaley.server.crm.recommendation.infrastructure.repository;

import com.shadiwaley.server.crm.recommendation.domain.RecommendationEventType;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendationEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CrmMatchRecommendationEventRepository extends JpaRepository<CrmMatchRecommendationEvent, UUID> {

    List<CrmMatchRecommendationEvent> findByRecommendationIdOrderByEventTimestampDesc(UUID recommendationId);

    Page<CrmMatchRecommendationEvent> findByRecommendationIdOrderByEventTimestampDesc(
            UUID recommendationId,
            Pageable pageable
    );

    @Query(value = """
        SELECT e FROM CrmMatchRecommendationEvent e
        LEFT JOIN FETCH e.actorEmployee ae
        WHERE e.recommendation.id = :recommendationId
        ORDER BY e.eventTimestamp DESC
    """, countQuery = """
        SELECT count(e) FROM CrmMatchRecommendationEvent e
        WHERE e.recommendation.id = :recommendationId
    """)
    Page<CrmMatchRecommendationEvent> findByRecommendationIdWithActor(
            @Param("recommendationId") UUID recommendationId,
            Pageable pageable
    );

    Optional<CrmMatchRecommendationEvent> findByRecommendationIdAndIdempotencyKey(
            UUID recommendationId,
            String idempotencyKey
    );

    Optional<CrmMatchRecommendationEvent> findTopByRecommendationIdAndShareAttemptIdAndEventTypeOrderByEventTimestampDesc(
            UUID recommendationId,
            UUID shareAttemptId,
            RecommendationEventType eventType
    );

    Optional<CrmMatchRecommendationEvent> findTopByRecommendationIdAndEventTypeOrderByEventTimestampDesc(
            UUID recommendationId,
            RecommendationEventType eventType
    );

    boolean existsByRecommendationIdAndShareAttemptIdAndEventType(
            UUID recommendationId,
            UUID shareAttemptId,
            RecommendationEventType eventType
    );

    List<CrmMatchRecommendationEvent> findByShareAttemptIdOrderByEventTimestampAsc(UUID shareAttemptId);
}
