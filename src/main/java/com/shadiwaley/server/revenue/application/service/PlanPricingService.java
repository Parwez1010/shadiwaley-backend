package com.shadiwaley.server.revenue.application.service;

import com.shadiwaley.server.revenue.domain.Money;
import com.shadiwaley.server.revenue.dto.request.PublishPriceRequest;
import com.shadiwaley.server.revenue.dto.response.PlanVersionResponse;
import com.shadiwaley.server.revenue.infrastructure.entity.*;
import com.shadiwaley.server.revenue.infrastructure.repository.*;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PlanPricingService {
    private final RevenuePlanRepository plans;
    private final RevenuePlanVersionRepository versions;
    private final RevenuePermissionService permissions;
    private final EntityManager entityManager;
    private final com.shadiwaley.server.audit.application.service.AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public RevenuePlanVersion acceptedVersion(String code, UUID expected) {
        RevenuePlan plan = plans.findByCodeAndActiveTrue(code)
                .orElseThrow(() -> new EntityNotFoundException("Active plan not found"));
        RevenuePlanVersion version = plan.getCurrentVersion();
        if (version == null) throw new IllegalStateException("Plan has no published version");
        if (expected != null && !expected.equals(version.getId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Price changed; refresh plans before checkout");
        return version;
    }

    @Transactional(readOnly = true)
    public List<PlanVersionResponse> history(String code) {
        permissions.assertCanViewDashboard();
        RevenuePlan plan = plans.findByCode(code).orElseThrow(() -> new EntityNotFoundException("Plan not found"));
        return versions.findByPlanIdOrderByVersionNumberDesc(plan.getId()).stream()
                .map(PlanVersionResponse::from).toList();
    }

    @Transactional
    public PlanVersionResponse publish(String code, PublishPriceRequest request) {
        permissions.assertCanViewDashboard();
        RevenuePlan plan = plans.findByCode(code).orElseThrow(() -> new EntityNotFoundException("Plan not found"));
        entityManager.refresh(plan, LockModeType.PESSIMISTIC_WRITE);
        RevenuePlanVersion previous = plan.getCurrentVersion();
        if (previous == null || !previous.getId().equals(request.expectedCurrentVersionId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Plan was changed by another publisher");
        var amount = Money.exactAmount(request.amount());
        Money.paise(amount, request.currency());
        if ("FREE_ONBOARDING".equals(code) ? amount.signum() != 0 : amount.signum() <= 0)
            throw new IllegalArgumentException("FREE must cost zero; paid plans must have a positive price");
        if (request.changeReason() == null || request.changeReason().isBlank())
            throw new IllegalArgumentException("Change reason is required");
        RevenuePlanVersion next = new RevenuePlanVersion();
        BeanUtils.copyProperties(previous, next, "id", "createdAt");
        next.setVersionNumber(Math.addExact(versions.highestVersionNumber(plan.getId()), 1));
        next.setAmount(amount);
        next.setCurrency(request.currency());
        next.setCreatedByEmployeeId(permissions.getCurrentEmployeeOrNull().getId());
        next.setChangeReason(request.changeReason().trim());
        versions.saveAndFlush(next);
        plan.setCurrentVersion(next);
        auditLogService.record(com.shadiwaley.server.audit.domain.AuditAction.PLAN_CHANGED,
                com.shadiwaley.server.audit.domain.AuditEntityType.SYSTEM, plan.getId(),
                "Published price version " + previous.getId() + " -> " + next.getId() + ": " + next.getChangeReason());
        return PlanVersionResponse.from(next);
    }
}
