package com.shadiwaley.server.revenue.infrastructure.repository;

import com.shadiwaley.server.revenue.infrastructure.entity.RevenuePlanVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface RevenuePlanVersionRepository extends JpaRepository<RevenuePlanVersion, UUID> {
    List<RevenuePlanVersion> findByPlanIdOrderByVersionNumberDesc(UUID planId);
    @org.springframework.data.jpa.repository.Query("select coalesce(max(v.versionNumber), 0) from RevenuePlanVersion v where v.plan.id = :planId")
    int highestVersionNumber(@org.springframework.data.repository.query.Param("planId") UUID planId);
}
