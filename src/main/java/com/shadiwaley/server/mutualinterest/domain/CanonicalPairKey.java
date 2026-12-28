package com.shadiwaley.server.mutualinterest.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Deterministic unordered canonical key matching PostgreSQL text codepoint ordering
 * (`profile_a_id::text COLLATE "C" < profile_b_id::text COLLATE "C"`).
 */
public record CanonicalPairKey(
        UUID profileAId,
        UUID profileBId,
        String pairKey
) {
    public static CanonicalPairKey of(UUID firstProfileId, UUID secondProfileId) {
        if (firstProfileId == null || secondProfileId == null) {
            throw new IllegalArgumentException("Both profile IDs are required to form a pair");
        }
        if (Objects.equals(firstProfileId, secondProfileId)) {
            throw new IllegalArgumentException("A profile cannot form a match pair with itself");
        }
        String firstStr = firstProfileId.toString();
        String secondStr = secondProfileId.toString();
        if (firstStr.compareTo(secondStr) < 0) {
            return new CanonicalPairKey(firstProfileId, secondProfileId, firstStr + ":" + secondStr);
        }
        return new CanonicalPairKey(secondProfileId, firstProfileId, secondStr + ":" + firstStr);
    }

    public static String pairKey(UUID firstProfileId, UUID secondProfileId) {
        return of(firstProfileId, secondProfileId).pairKey();
    }

    public boolean isSideA(UUID profileId) {
        return Objects.equals(profileAId, profileId);
    }
}
