package com.shadiwaley.server.availability.infrastructure.specification;

import com.shadiwaley.server.availability.infrastructure.entity.ProfileUnavailableStatusView;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

/**
 * Reusable JPA Specification predicate ensuring profiles unavailable by EITHER
 * (a) an ACTIVE or PERMANENT confirmation lock, OR (b) an unclosed ACCEPTED proposal
 * or rishta request are excluded from paginated matchmaking and browse queries at SQL level.
 */
public final class ProfileAvailabilitySpecifications {

    private ProfileAvailabilitySpecifications() {
    }

    public static Specification<UserProfile> notLocked() {
        return (root, query, cb) -> {
            if (query == null) {
                return cb.conjunction();
            }
            Subquery<Integer> subquery = query.subquery(Integer.class);
            Root<ProfileUnavailableStatusView> unavailableRoot = subquery.from(ProfileUnavailableStatusView.class);
            subquery.select(cb.literal(1));
            subquery.where(cb.equal(unavailableRoot.get("profileId"), root.get("id")));
            return cb.not(cb.exists(subquery));
        };
    }
}
