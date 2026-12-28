package com.shadiwaley.server.fastmatch.infrastructure.entity;

import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.fastmatch.domain.CrmMatchShortlistStatus;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "crm_match_shortlist",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_crm_match_shortlist_pair", columnNames = {"customer_profile_id", "candidate_profile_id"})
        }
)
public class CrmMatchShortlist {

    @Id
    private UUID id;

    @Version
    @Column(nullable = false)
    private Long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_profile_id", nullable = false)
    private UserProfile customerProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_profile_id", nullable = false)
    private UserProfile candidateProfile;

    @Column(name = "pair_key", nullable = false, length = 80)
    private String pairKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crm_case_id")
    private CrmCase crmCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "added_by_employee_id")
    private EmployeeAccount addedByEmployee;

    @Column(name = "added_by_name", length = 150)
    private String addedByName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CrmMatchShortlistStatus status = CrmMatchShortlistStatus.SHORTLISTED;

    @Column(name = "match_score")
    private Integer matchScore;

    @Column(name = "why_this_match", length = 500)
    private String whyThisMatch;

    @Column(length = 500)
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recommendation_id")
    private CrmMatchRecommendation recommendation;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    @PrePersist
    public void prePersist() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID();
        if (status == null) status = CrmMatchShortlistStatus.SHORTLISTED;
        if (pairKey == null && customerProfile != null && candidateProfile != null) {
            pairKey = CanonicalPairKey.pairKey(customerProfile.getId(), candidateProfile.getId());
        }
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = Instant.now();
    }
}
