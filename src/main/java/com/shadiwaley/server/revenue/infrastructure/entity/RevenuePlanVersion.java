package com.shadiwaley.server.revenue.infrastructure.entity;

import com.shadiwaley.server.revenue.domain.BillingType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Immutable;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Append-only commercial terms. Database triggers enforce immutability as well. */
@Entity
@Table(name = "revenue_plan_version")
@Immutable
@Getter
@Setter
public class RevenuePlanVersion {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "plan_id", nullable = false)
    private RevenuePlan plan;
    @Column(nullable = false) private Integer versionNumber;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    @Column(nullable = false, length = 10) private String currency;
    private Integer durationDays;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private BillingType billingType;
    @Column(columnDefinition = "TEXT") private String features;
    @Column(nullable = false) private Integer rishtaRequestsPerMonth;
    @Column(nullable = false) private Integer profilesPerWeek;
    @Column(nullable = false) private boolean browseProfiles;
    @Column(nullable = false) private boolean familyChat;
    @Column(nullable = false) private boolean autopilotDispatch;
    @Column(nullable = false) private boolean dedicatedCrm;
    @Column(nullable = false) private boolean meetingCoordination;
    @Column(nullable = false) private boolean priorityProfileReview;
    @Column(nullable = false) private Instant createdAt;
    private UUID createdByEmployeeId;
    @Column(nullable = false, columnDefinition = "TEXT") private String changeReason;

    @PrePersist void initialize() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
    }

    /** Detached compatibility view; never save this object as a catalog entity. */
    public RevenuePlan toPlanView() {
        RevenuePlan view = new RevenuePlan();
        BeanUtils.copyProperties(plan, view);
        BeanUtils.copyProperties(this, view, "id", "createdAt", "plan");
        view.setPrice(amount);
        view.setCurrentVersion(this);
        return view;
    }
}
