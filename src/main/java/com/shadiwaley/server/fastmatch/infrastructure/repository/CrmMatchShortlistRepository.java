package com.shadiwaley.server.fastmatch.infrastructure.repository;

import com.shadiwaley.server.fastmatch.domain.CrmMatchShortlistStatus;
import com.shadiwaley.server.fastmatch.infrastructure.entity.CrmMatchShortlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CrmMatchShortlistRepository extends JpaRepository<CrmMatchShortlist, UUID> {

    Optional<CrmMatchShortlist> findByCustomerProfileIdAndCandidateProfileId(
            UUID customerProfileId,
            UUID candidateProfileId
    );

    long countByCustomerProfileIdAndStatus(UUID customerProfileId, CrmMatchShortlistStatus status);
}
