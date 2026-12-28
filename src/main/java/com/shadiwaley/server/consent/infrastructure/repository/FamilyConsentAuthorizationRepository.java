package com.shadiwaley.server.consent.infrastructure.repository;

import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FamilyConsentAuthorizationRepository extends JpaRepository<FamilyConsentAuthorization, UUID> {

    Optional<FamilyConsentAuthorization> findByAuthorizingProfileIdAndIdempotencyKey(
            UUID authorizingProfileId,
            String idempotencyKey
    );

    List<FamilyConsentAuthorization> findByPairKeyOrderByAuthorizedAtDesc(String pairKey);

    List<FamilyConsentAuthorization> findByPairKeyAndAuthorizingProfileIdOrderByAuthorizedAtDesc(
            String pairKey,
            UUID authorizingProfileId
    );

    List<FamilyConsentAuthorization> findByAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(
            UUID authorizingProfileId,
            ConsentAuthorizationStatus status
    );

    List<FamilyConsentAuthorization> findByAuthorizingProfileIdAndAuthorizedActionAndStatusOrderByAuthorizedAtDesc(
            UUID authorizingProfileId,
            AuthorizedActionType authorizedAction,
            ConsentAuthorizationStatus status
    );

    List<FamilyConsentAuthorization> findByPairKeyAndAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(
            String pairKey,
            UUID authorizingProfileId,
            ConsentAuthorizationStatus status
    );

    List<FamilyConsentAuthorization> findByProposalIdOrderByAuthorizedAtDesc(UUID proposalId);

    List<FamilyConsentAuthorization> findByRecommendationIdOrderByAuthorizedAtDesc(UUID recommendationId);

    List<FamilyConsentAuthorization> findByPairKeyInAndStatus(
            Collection<String> pairKeys,
            ConsentAuthorizationStatus status
    );

    boolean existsByPairKeyAndAuthorizingProfileIdAndStatus(
            String pairKey,
            UUID authorizingProfileId,
            ConsentAuthorizationStatus status
    );
}
