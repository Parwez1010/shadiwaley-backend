package com.shadiwaley.server.profile.infrastructure.repository;

import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.specification.UserProfileSpecifications;
import com.shadiwaley.server.user.domain.UserSide;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID>, JpaSpecificationExecutor<UserProfile> {
    Optional<UserProfile> findByUserAccountId(UUID userAccountId);
    Optional<UserProfile> findByDisplayId(String displayId);
    Optional<UserProfile> findByDisplayIdIgnoreCase(String displayId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM UserProfile p WHERE p.id = :id")
    Optional<UserProfile> findByIdForUpdate(@Param("id") UUID id);

    long countByProfileStatus(ProfileStatus profileStatus);

    List<UserProfile> findTop20ByProfileStatusOrderByCreatedAtDesc(ProfileStatus profileStatus);

    Page<UserProfile> findAll(Pageable pageable);

    default Page<UserProfile> findAllEligibleMatches(
            Object side,
            Object religion,
            UUID profileId,
            Pageable pageable
    ) {
        return findAll(UserProfileSpecifications.eligibleMatchesBySideAndReligion(side, religion, profileId), pageable);
    }

    default Page<UserProfile> findAllEligibleMatches(
            UserSide sourceSide,
            UUID sourceProfileId,
            Pageable pageable
    ) {
        return findAll(UserProfileSpecifications.eligibleMatchesBySide(sourceSide, sourceProfileId), pageable);
    }

    default List<UserProfile> findAllEligibleMatchesList(
            UserSide sourceSide,
            UUID sourceProfileId
    ) {
        return findAll(UserProfileSpecifications.eligibleMatchesBySide(sourceSide, sourceProfileId));
    }

    default List<UserProfile> findFilteredEligibleMatchesList(
            UserSide sourceSide,
            UUID sourceProfileId,
            Boolean verifiedOnly,
            Short minAge,
            Short maxAge,
            Integer minIncome,
            Integer maxIncome,
            String education,
            String professionType,
            String familyType
    ) {
        return findAll(UserProfileSpecifications.filteredEligibleMatches(
                sourceSide,
                sourceProfileId,
                verifiedOnly,
                minAge,
                maxAge,
                minIncome,
                maxIncome,
                education,
                professionType,
                familyType
        ));
    }

    @Query("""
        SELECT DISTINCT p.education
        FROM UserProfile p
        WHERE p.education IS NOT NULL
        ORDER BY p.education
    """)
    List<String> findDistinctEducation();

    @Query("""
        SELECT DISTINCT p.professionType
        FROM UserProfile p
        WHERE p.professionType IS NOT NULL
        ORDER BY p.professionType
    """)
    List<String> findDistinctProfessionTypes();

    @Query("""
        SELECT DISTINCT p.familyType
        FROM UserProfile p
        WHERE p.familyType IS NOT NULL
        ORDER BY p.familyType
    """)
    List<String> findDistinctFamilyTypes();
}
