package com.shadiwaley.server.revenue.dto.response;

import com.shadiwaley.server.revenue.infrastructure.entity.RevenuePlanVersion;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PlanVersionResponse(UUID id, String planCode, int versionNumber,
        BigDecimal amount, String currency, Integer durationDays, String billingType,
        Instant createdAt, UUID createdByEmployeeId, String changeReason) {
    public static PlanVersionResponse from(RevenuePlanVersion v) {
        return new PlanVersionResponse(v.getId(), v.getPlan().getCode(), v.getVersionNumber(),
                v.getAmount(), v.getCurrency(), v.getDurationDays(), v.getBillingType().name(),
                v.getCreatedAt(), v.getCreatedByEmployeeId(), v.getChangeReason());
    }
}
