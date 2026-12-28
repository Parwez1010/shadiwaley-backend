package com.shadiwaley.server.profile.infrastructure.specification;

import com.shadiwaley.server.availability.infrastructure.specification.ProfileAvailabilitySpecifications;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.user.domain.UserSide;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class UserProfileSpecifications {

    private UserProfileSpecifications() {}

    public static Specification<UserProfile> filteredEligibleMatches(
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
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Join userAccount to match candidates on the opposite side
            Join<UserProfile, UserAccount> accountJoin = root.join("userAccount", JoinType.INNER);
            if (sourceSide != null) {
                predicates.add(cb.notEqual(accountJoin.get("side"), sourceSide));
            }

            // 2. Exclude source profile itself
            if (sourceProfileId != null) {
                predicates.add(cb.notEqual(root.get("id"), sourceProfileId));
            }

            // 3. Status filter: VERIFIED only or (LIVE or VERIFIED)
            if (Boolean.TRUE.equals(verifiedOnly)) {
                predicates.add(cb.equal(root.get("profileStatus"), ProfileStatus.VERIFIED));
            } else {
                predicates.add(root.get("profileStatus").in(ProfileStatus.LIVE, ProfileStatus.VERIFIED));
            }

            // 4. Optional age range
            if (minAge != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("candidateAge"), minAge));
            }
            if (maxAge != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("candidateAge"), maxAge));
            }

            // 5. Optional income range
            if (minIncome != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("monthlyIncome"), minIncome));
            }
            if (maxIncome != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("monthlyIncome"), maxIncome));
            }

            // 6. Optional education (case-insensitive, trimmed, only when non-blank)
            if (education != null && !education.trim().isBlank()) {
                String cleanEdu = education.trim().toLowerCase();
                predicates.add(cb.equal(cb.lower(cb.trim(root.get("education"))), cleanEdu));
            }

            // 7. Optional professionType (case-insensitive, trimmed, only when non-blank)
            if (professionType != null && !professionType.trim().isBlank()) {
                String cleanProf = professionType.trim().toLowerCase();
                predicates.add(cb.equal(cb.lower(cb.trim(root.get("professionType"))), cleanProf));
            }

            // 8. Optional familyType (case-insensitive, trimmed, only when non-blank)
            if (familyType != null && !familyType.trim().isBlank()) {
                String cleanFamily = familyType.trim().toLowerCase();
                predicates.add(cb.equal(cb.lower(cb.trim(root.get("familyType"))), cleanFamily));
            }

            // 9. Exclude profiles locked in a confirmed rishta (ACTIVE or PERMANENT lock)
            predicates.add(ProfileAvailabilitySpecifications.notLocked().toPredicate(root, query, cb));

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<UserProfile> eligibleMatchesBySide(
            UserSide sourceSide,
            UUID sourceProfileId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Join<UserProfile, UserAccount> accountJoin = root.join("userAccount", JoinType.INNER);
            if (sourceSide != null) {
                predicates.add(cb.notEqual(accountJoin.get("side"), sourceSide));
            }
            if (sourceProfileId != null) {
                predicates.add(cb.notEqual(root.get("id"), sourceProfileId));
            }
            predicates.add(root.get("profileStatus").in(ProfileStatus.LIVE, ProfileStatus.VERIFIED));
            predicates.add(ProfileAvailabilitySpecifications.notLocked().toPredicate(root, query, cb));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<UserProfile> eligibleMatchesBySideAndReligion(
            Object side,
            Object religion,
            UUID profileId
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Join<UserProfile, UserAccount> accountJoin = root.join("userAccount", JoinType.INNER);
            if (side != null) {
                predicates.add(cb.notEqual(accountJoin.get("side"), side));
            }
            if (religion != null) {
                predicates.add(cb.equal(root.get("religion"), religion));
            }
            if (profileId != null) {
                predicates.add(cb.notEqual(root.get("id"), profileId));
            }
            predicates.add(cb.equal(root.get("profileStatus"), ProfileStatus.LIVE));
            predicates.add(ProfileAvailabilitySpecifications.notLocked().toPredicate(root, query, cb));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}

