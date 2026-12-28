package com.shadiwaley.server.rishtapipeline.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.availability.dto.request.ConfirmationLockBackfillRequest;
import com.shadiwaley.server.availability.dto.request.ResumePausedProposalRequest;
import com.shadiwaley.server.availability.dto.response.ConfirmationLockBackfillResponse;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.crm.application.service.CrmCaseHandoffService;
import com.shadiwaley.server.crm.domain.CrmFollowUpChannel;
import com.shadiwaley.server.crm.domain.CrmFollowUpStatus;
import com.shadiwaley.server.crm.domain.CrmTimelineEventType;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCaseTimeline;
import com.shadiwaley.server.crm.infrastructure.entity.CrmFollowUp;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseTimelineRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmFollowUpRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmTimelineRepository;
import com.shadiwaley.server.chat.infrastructure.entity.FamilyChatRoom;
import com.shadiwaley.server.chat.infrastructure.repository.FamilyChatRoomRepository;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.milestone.domain.EngagementState;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.domain.EmployeeStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.milestone.application.service.RelationshipMilestoneService;
import com.shadiwaley.server.milestone.domain.MilestonePipelineFilter;
import com.shadiwaley.server.milestone.domain.NikahState;
import com.shadiwaley.server.milestone.domain.NikahVerificationStatus;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import com.shadiwaley.server.milestone.domain.RelationshipStageResolver;
import com.shadiwaley.server.milestone.dto.response.AdminRelationshipMilestoneResponse;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.dto.MutualInterestPairResponse;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.proposal.application.service.ProposalLifecycleService;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.dto.response.ProposalResponse;
import com.shadiwaley.server.proposal.dto.response.ProposalStatusHistoryResponse;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.entity.ProposalStatusHistory;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalStatusHistoryRepository;
import com.shadiwaley.server.revenue.application.service.RevenueService;
import com.shadiwaley.server.revenue.domain.RevenuePaymentStatus;
import com.shadiwaley.server.revenue.dto.response.SubscriptionResponse;
import com.shadiwaley.server.revenue.infrastructure.entity.FamilySubscription;
import com.shadiwaley.server.revenue.infrastructure.repository.FamilySubscriptionRepository;
import com.shadiwaley.server.rishta.dto.response.RishtaRequestResponse;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhase;
import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import com.shadiwaley.server.rishtapipeline.dto.request.AddRishtaPipelineNoteRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.AssignPipelineOwnerRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.BulkAssignPipelineRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.CreatePipelineFollowUpRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.LegacyCaseBackfillRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.ReassignAgentProposalsRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.UpdateRishtaPipelineStageRequest;
import com.shadiwaley.server.rishtapipeline.dto.response.*;
import com.shadiwaley.server.rishtapipeline.infrastructure.entity.ProposalLifecyclePhaseView;
import com.shadiwaley.server.rishtapipeline.infrastructure.entity.RishtaPipelineNote;
import com.shadiwaley.server.rishtapipeline.infrastructure.repository.ProposalLifecyclePhaseRepository;
import com.shadiwaley.server.rishtapipeline.infrastructure.repository.RishtaPipelineNoteRepository;
import com.shadiwaley.server.rishtapipeline.infrastructure.repository.RishtaPipelineQueryRepository;
import com.shadiwaley.server.subscription.domain.SubscriptionStatus;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RishtaPipelineService {

    public static final int MAX_KANBAN_COLUMN_SIZE = 50;
    public static final int MAX_BULK_BATCH_SIZE = 50;
    public static final int MAX_CSV_EXPORT_ROWS = 2000;

    private final ProposalRepository proposalRepository;
    private final RishtaPipelineQueryRepository pipelineQueryRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final CrmFollowUpRepository crmFollowUpRepository;
    private final RishtaPipelineNoteRepository noteRepository;
    private final FamilySubscriptionRepository familySubscriptionRepository;

    private final RevenueService revenueService;

    private final RishtaPipelineMapper mapper;
    private final RishtaPipelinePermissionService permissionService;
    private final RishtaPipelineStageResolver stageResolver;
    private final ProposalTransitionPolicy transitionPolicy;
    private final ProposalLifecycleService proposalLifecycleService;
    private final AuditLogService auditLogService;
    private final CrmTimelineRepository crmTimelineRepository;
    private final ProposalStatusHistoryRepository proposalStatusHistoryRepository;
    private final CrmCaseTimelineRepository crmCaseTimelineRepository;
    private final MutualInterestService mutualInterestService;
    private final FamilyConsentService familyConsentService;
    private final CrmCaseHandoffService crmCaseHandoffService;
    private final EmployeeAccountRepository employeeAccountRepository;
    private RelationshipMilestoneService relationshipMilestoneService;
    private ProposalLifecyclePhaseRepository proposalLifecyclePhaseRepository;
    private ProfileAvailabilityService profileAvailabilityService;
    private RishtaRequestRepository rishtaRequestRepository;
    private FamilyChatRoomRepository familyChatRoomRepository;
    private RishtaReconciliationService rishtaReconciliationService;
    private RishtaPipelineBulkAssignItemExecutor bulkAssignItemExecutor;

    @Autowired(required = false)
    public void setRishtaReconciliationService(@Lazy RishtaReconciliationService rishtaReconciliationService) {
        this.rishtaReconciliationService = rishtaReconciliationService;
    }

    @Autowired(required = false)
    public void setBulkAssignItemExecutor(@Lazy RishtaPipelineBulkAssignItemExecutor bulkAssignItemExecutor) {
        this.bulkAssignItemExecutor = bulkAssignItemExecutor;
    }

    @Autowired(required = false)
    public void setFamilyChatRoomRepository(FamilyChatRoomRepository familyChatRoomRepository) {
        this.familyChatRoomRepository = familyChatRoomRepository;
    }

    @Autowired(required = false)
    public void setRelationshipMilestoneService(@Lazy RelationshipMilestoneService relationshipMilestoneService) {
        this.relationshipMilestoneService = relationshipMilestoneService;
    }

    @Autowired(required = false)
    public void setProposalLifecyclePhaseRepository(ProposalLifecyclePhaseRepository proposalLifecyclePhaseRepository) {
        this.proposalLifecyclePhaseRepository = proposalLifecyclePhaseRepository;
    }

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    @Autowired(required = false)
    public void setRishtaRequestRepository(RishtaRequestRepository rishtaRequestRepository) {
        this.rishtaRequestRepository = rishtaRequestRepository;
    }

    public RishtaPipelineService(
            ProposalRepository proposalRepository,
            RishtaPipelineQueryRepository pipelineQueryRepository,
            ParentProfileRepository parentProfileRepository,
            CrmFollowUpRepository crmFollowUpRepository,
            RishtaPipelineNoteRepository noteRepository,
            FamilySubscriptionRepository familySubscriptionRepository,
            RevenueService revenueService,
            RishtaPipelineMapper mapper,
            RishtaPipelinePermissionService permissionService,
            RishtaPipelineStageResolver stageResolver,
            ProposalTransitionPolicy transitionPolicy,
            ProposalLifecycleService proposalLifecycleService,
            AuditLogService auditLogService,
            CrmTimelineRepository crmTimelineRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            CrmCaseTimelineRepository crmCaseTimelineRepository
    ) {
        this(
                proposalRepository,
                pipelineQueryRepository,
                parentProfileRepository,
                crmFollowUpRepository,
                noteRepository,
                familySubscriptionRepository,
                revenueService,
                mapper,
                permissionService,
                stageResolver,
                transitionPolicy,
                proposalLifecycleService,
                auditLogService,
                crmTimelineRepository,
                proposalStatusHistoryRepository,
                crmCaseTimelineRepository,
                null,
                null,
                null,
                null
        );
    }

    public RishtaPipelineService(
            ProposalRepository proposalRepository,
            RishtaPipelineQueryRepository pipelineQueryRepository,
            ParentProfileRepository parentProfileRepository,
            CrmFollowUpRepository crmFollowUpRepository,
            RishtaPipelineNoteRepository noteRepository,
            FamilySubscriptionRepository familySubscriptionRepository,
            RevenueService revenueService,
            RishtaPipelineMapper mapper,
            RishtaPipelinePermissionService permissionService,
            RishtaPipelineStageResolver stageResolver,
            ProposalTransitionPolicy transitionPolicy,
            ProposalLifecycleService proposalLifecycleService,
            AuditLogService auditLogService,
            CrmTimelineRepository crmTimelineRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            CrmCaseTimelineRepository crmCaseTimelineRepository,
            MutualInterestService mutualInterestService,
            FamilyConsentService familyConsentService
    ) {
        this(
                proposalRepository,
                pipelineQueryRepository,
                parentProfileRepository,
                crmFollowUpRepository,
                noteRepository,
                familySubscriptionRepository,
                revenueService,
                mapper,
                permissionService,
                stageResolver,
                transitionPolicy,
                proposalLifecycleService,
                auditLogService,
                crmTimelineRepository,
                proposalStatusHistoryRepository,
                crmCaseTimelineRepository,
                mutualInterestService,
                familyConsentService,
                null,
                null
        );
    }

    @Autowired
    public RishtaPipelineService(
            ProposalRepository proposalRepository,
            RishtaPipelineQueryRepository pipelineQueryRepository,
            ParentProfileRepository parentProfileRepository,
            CrmFollowUpRepository crmFollowUpRepository,
            RishtaPipelineNoteRepository noteRepository,
            FamilySubscriptionRepository familySubscriptionRepository,
            RevenueService revenueService,
            RishtaPipelineMapper mapper,
            RishtaPipelinePermissionService permissionService,
            RishtaPipelineStageResolver stageResolver,
            ProposalTransitionPolicy transitionPolicy,
            ProposalLifecycleService proposalLifecycleService,
            AuditLogService auditLogService,
            CrmTimelineRepository crmTimelineRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            CrmCaseTimelineRepository crmCaseTimelineRepository,
            MutualInterestService mutualInterestService,
            FamilyConsentService familyConsentService,
            CrmCaseHandoffService crmCaseHandoffService,
            EmployeeAccountRepository employeeAccountRepository
    ) {
        this.proposalRepository = proposalRepository;
        this.pipelineQueryRepository = pipelineQueryRepository;
        this.parentProfileRepository = parentProfileRepository;
        this.crmFollowUpRepository = crmFollowUpRepository;
        this.noteRepository = noteRepository;
        this.familySubscriptionRepository = familySubscriptionRepository;
        this.revenueService = revenueService;
        this.mapper = mapper;
        this.permissionService = permissionService;
        this.stageResolver = stageResolver;
        this.transitionPolicy = transitionPolicy;
        this.proposalLifecycleService = proposalLifecycleService;
        this.auditLogService = auditLogService;
        this.crmTimelineRepository = crmTimelineRepository;
        this.proposalStatusHistoryRepository = proposalStatusHistoryRepository;
        this.crmCaseTimelineRepository = crmCaseTimelineRepository;
        this.mutualInterestService = mutualInterestService;
        this.familyConsentService = familyConsentService;
        this.crmCaseHandoffService = crmCaseHandoffService;
        this.employeeAccountRepository = employeeAccountRepository;
    }

    @Transactional(readOnly = true)
    public RishtaPipelinePageResponse getPipeline(
            int page,
            int size,
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            LocalDate fromDate,
            LocalDate toDate,
            String sort
    ) {
        return getPipeline(
                page, size, search, stage, status, crmEmployeeId,
                fromProfileId, toProfileId, district, side, planCode,
                paymentStatus, subscriptionStatus, overdueOnly, null, null,
                fromDate, toDate, sort
        );
    }

    @Transactional(readOnly = true)
    public RishtaPipelinePageResponse getPipeline(
            int page,
            int size,
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            ProposalSourceType sourceType,
            LocalDate fromDate,
            LocalDate toDate,
            String sort
    ) {
        return getPipeline(
                page, size, search, stage, status, crmEmployeeId,
                fromProfileId, toProfileId, district, side, planCode,
                paymentStatus, subscriptionStatus, overdueOnly, unassignedOnly,
                sourceType, fromDate, toDate, sort, null
        );
    }

    @Transactional(readOnly = true)
    public RishtaPipelinePageResponse getPipeline(
            int page,
            int size,
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            ProposalSourceType sourceType,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            MilestonePipelineFilter milestoneFilter
    ) {
        return getPipeline(
                page, size, search, stage, status, crmEmployeeId,
                fromProfileId, toProfileId, district, side, planCode,
                paymentStatus, subscriptionStatus, overdueOnly, unassignedOnly,
                sourceType, fromDate, toDate, sort, milestoneFilter, null, null
        );
    }

    @Transactional(readOnly = true)
    public RishtaPipelinePageResponse getPipeline(
            int page,
            int size,
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            ProposalSourceType sourceType,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            MilestonePipelineFilter milestoneFilter,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly
    ) {
        return getPipeline(
                page, size, search, stage, status, crmEmployeeId,
                fromProfileId, toProfileId, district, side, planCode,
                paymentStatus, subscriptionStatus, overdueOnly, unassignedOnly,
                null, sourceType, fromDate, toDate, sort, milestoneFilter, phase, pausedOnly
        );
    }

    @Transactional(readOnly = true)
    public RishtaPipelinePageResponse getPipeline(
            int page,
            int size,
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            Boolean needsReconciliationOnly,
            ProposalSourceType sourceType,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            MilestonePipelineFilter milestoneFilter,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        if (phase == RishtaLifecyclePhase.MATCHING) {
            return emptyPage(safePage, safeSize);
        }

        RishtaPipelineQueryRepository.PipelineQueryFilter filter = buildPipelineFilter(
                search, stage, status, crmEmployeeId, fromProfileId, toProfileId,
                district, side, planCode, paymentStatus, subscriptionStatus,
                overdueOnly, unassignedOnly, needsReconciliationOnly,
                sourceType, fromDate, toDate, sort, milestoneFilter, phase, pausedOnly
        );
        if (filter == null) {
            return emptyPage(safePage, safeSize);
        }

        Page<Proposal> proposals = pipelineQueryRepository.search(filter, pageable);
        List<RishtaPipelineItemResponse> items = mapProposalsBatch(proposals.getContent());

        return RishtaPipelinePageResponse.builder()
                .items(items)
                .page(proposals.getNumber())
                .size(proposals.getSize())
                .totalElements(proposals.getTotalElements())
                .totalPages(proposals.getTotalPages())
                .last(proposals.isLast())
                .build();
    }

    private RishtaPipelinePageResponse emptyPage(int page, int size) {
        return RishtaPipelinePageResponse.builder()
                .items(List.of())
                .page(page)
                .size(size)
                .totalElements(0)
                .totalPages(0)
                .last(true)
                .build();
    }

    private RishtaPipelineQueryRepository.PipelineQueryFilter buildPipelineFilter(
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            Boolean needsReconciliationOnly,
            ProposalSourceType sourceType,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            MilestonePipelineFilter milestoneFilter,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly
    ) {
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        boolean isAdmin = permissionService.isPortfolioWideViewer(employee);

        UUID scopedAgentEmployeeId = isAdmin ? null : employee.getId();
        UUID effectiveCrmEmployeeId = isAdmin ? crmEmployeeId : null;
        Boolean effectiveUnassignedOnly = isAdmin ? unassignedOnly : null;

        List<ProposalStatus> effectiveStatuses = resolveEffectiveStatuses(stage, status);
        if (effectiveStatuses != null && effectiveStatuses.isEmpty()) {
            return null;
        }

        RevenuePaymentStatus parsedPaymentStatus = parseEnum(paymentStatus, RevenuePaymentStatus.class, "paymentStatus");
        SubscriptionStatus parsedSubscriptionStatus = parseEnum(subscriptionStatus, SubscriptionStatus.class, "subscriptionStatus");

        Instant from = fromDate != null
                ? fromDate.atStartOfDay(ZoneId.systemDefault()).toInstant()
                : null;

        Instant to = toDate != null
                ? toDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                : null;

        Set<UUID> flaggedIds = null;
        if (Boolean.TRUE.equals(needsReconciliationOnly)) {
            flaggedIds = rishtaReconciliationService != null
                    ? rishtaReconciliationService.findProposalReconciliationIssuesMap().keySet()
                    : Set.of();
        }

        return new RishtaPipelineQueryRepository.PipelineQueryFilter(
                isBlank(search) ? null : search.trim(),
                effectiveStatuses,
                scopedAgentEmployeeId,
                effectiveCrmEmployeeId,
                effectiveUnassignedOnly,
                sourceType,
                fromProfileId,
                toProfileId,
                isBlank(district) ? null : district.trim(),
                isBlank(side) ? null : side.trim(),
                isBlank(planCode) ? null : planCode.trim(),
                parsedPaymentStatus,
                parsedSubscriptionStatus,
                overdueOnly,
                from,
                to,
                sort,
                milestoneFilter,
                phase,
                pausedOnly,
                needsReconciliationOnly,
                flaggedIds
        );
    }

    private List<ProposalStatus> resolveEffectiveStatuses(RishtaPipelineStage stage, ProposalStatus status) {
        if (status != null && stage != null) {
            return stageResolver.toProposalStatuses(stage).contains(status)
                    ? List.of(status)
                    : List.of();
        }
        if (status != null) {
            return List.of(status);
        }
        if (stage != null) {
            return stageResolver.toProposalStatuses(stage);
        }
        return null;
    }

    private <E extends Enum<E>> E parseEnum(String value, Class<E> enumClass, String fieldName) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return Enum.valueOf(enumClass, value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid " + fieldName + ": " + value);
        }
    }

    @Transactional(readOnly = true)
    public RishtaPipelineItemResponse getPipelineItem(UUID proposalId) {

        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        permissionService.assertCanViewProposal(proposal);

        return mapProposal(proposal);
    }

    private List<RishtaPipelineItemResponse> mapProposalsBatch(List<Proposal> proposals) {
        if (proposals == null || proposals.isEmpty()) {
            return List.of();
        }

        List<UUID> proposalIds = proposals.stream().map(Proposal::getId).toList();
        Set<UUID> parentUserIds = new HashSet<>();
        Set<UUID> fromUserIds = new HashSet<>();

        for (Proposal p : proposals) {
            if (p.getFromProfile() != null && p.getFromProfile().getUserAccount() != null) {
                UUID uid = p.getFromProfile().getUserAccount().getId();
                parentUserIds.add(uid);
                fromUserIds.add(uid);
            }
            if (p.getToProfile() != null && p.getToProfile().getUserAccount() != null) {
                parentUserIds.add(p.getToProfile().getUserAccount().getId());
            }
        }

        Map<UUID, ParentProfile> parentByUserId = parentUserIds.isEmpty()
                ? Map.of()
                : parentProfileRepository.findByUserAccountIdIn(parentUserIds).stream()
                .collect(Collectors.toMap(
                        pp -> pp.getUserAccount().getId(),
                        pp -> pp,
                        (a, b) -> a
                ));

        Map<UUID, CrmFollowUp> latestFollowUpByProposal = new HashMap<>();
        for (CrmFollowUp fu : crmFollowUpRepository.findByProposal_IdInOrderByScheduledAtDesc(proposalIds)) {
            if (fu.getProposal() != null) {
                latestFollowUpByProposal.putIfAbsent(fu.getProposal().getId(), fu);
            }
        }

        Map<UUID, RishtaPipelineNote> latestNoteByProposal = new HashMap<>();
        for (RishtaPipelineNote note : noteRepository.findByProposalIdInOrderByCreatedAtDesc(proposalIds)) {
            if (note.getProposal() != null) {
                latestNoteByProposal.putIfAbsent(note.getProposal().getId(), note);
            }
        }

        Map<UUID, SubscriptionResponse> subscriptionByUserId = new HashMap<>();
        if (!fromUserIds.isEmpty()) {
            for (FamilySubscription fs : familySubscriptionRepository.findByUserAccountIdInAndCurrentSubscriptionTrueOrderByCreatedAtDesc(fromUserIds)) {
                subscriptionByUserId.putIfAbsent(
                        fs.getUserAccount().getId(),
                        SubscriptionResponse.builder()
                                .subscriptionId(fs.getId())
                                .businessId(fs.getBusinessId())
                                .userId(fs.getUserAccount().getId())
                                .profileId(fs.getUserProfile() != null ? fs.getUserProfile().getId() : null)
                                .planCode(fs.getPlanCode())
                                .planName(fs.getPlanName())
                                .amount(fs.getAmount())
                                .currency(fs.getCurrency())
                                .subscriptionStatus(fs.getSubscriptionStatus())
                                .paymentStatus(fs.getPaymentStatus())
                                .startAt(fs.getStartAt())
                                .endAt(fs.getEndAt())
                                .assignedByName(fs.getAssignedByName())
                                .build()
                );
            }
        }

        List<String> pairKeys = proposals.stream()
                .filter(p -> p.getFromProfile() != null && p.getToProfile() != null)
                .map(p -> CanonicalPairKey.pairKey(p.getFromProfile().getId(), p.getToProfile().getId()))
                .distinct()
                .toList();
        Map<String, MatchInterestPair> pairByKey = mutualInterestService != null
                ? mutualInterestService.findPairsByKeys(pairKeys)
                : Map.of();

        Map<UUID, RelationshipMilestoneState> milestoneByProposal = relationshipMilestoneService != null
                ? relationshipMilestoneService.getStateMapByProposalIds(proposalIds)
                : Map.of();

        Map<UUID, ProposalLifecyclePhaseView> phaseByProposal = proposalLifecyclePhaseRepository != null
                ? proposalLifecyclePhaseRepository.findByProposalIdIn(proposalIds).stream()
                .collect(Collectors.toMap(ProposalLifecyclePhaseView::getProposalId, v -> v, (a, b) -> a))
                : Map.of();

        Map<UUID, FamilyChatRoom> chatRoomByProposal = new HashMap<>();
        if (familyChatRoomRepository != null) {
            for (FamilyChatRoom room : familyChatRoomRepository.findByProposalIdIn(proposalIds)) {
                if (room.getProposal() != null) {
                    chatRoomByProposal.putIfAbsent(room.getProposal().getId(), room);
                }
            }
            List<UUID> rishtaIds = proposals.stream()
                    .map(p -> p.getRishtaRequest() != null ? p.getRishtaRequest().getId() : null)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            if (!rishtaIds.isEmpty()) {
                Map<UUID, FamilyChatRoom> byRishta = familyChatRoomRepository.findByRishtaRequestIdIn(rishtaIds).stream()
                        .filter(r -> r.getRishtaRequest() != null)
                        .collect(Collectors.toMap(r -> r.getRishtaRequest().getId(), r -> r, (a, b) -> a));
                for (Proposal p : proposals) {
                    if (!chatRoomByProposal.containsKey(p.getId()) && p.getRishtaRequest() != null) {
                        FamilyChatRoom fallback = byRishta.get(p.getRishtaRequest().getId());
                        if (fallback != null) {
                            chatRoomByProposal.put(p.getId(), fallback);
                        }
                    }
                }
            }
        }

        Map<UUID, List<String>> issuesByProposal = rishtaReconciliationService != null
                ? rishtaReconciliationService.findProposalReconciliationIssuesMap()
                : Map.of();

        boolean hideChatMonitorForOps = permissionService != null && permissionService.isCurrentViewerOpsManager();
        return proposals.stream().map(proposal -> {
            UUID fromUserId = proposal.getFromProfile() != null && proposal.getFromProfile().getUserAccount() != null
                    ? proposal.getFromProfile().getUserAccount().getId()
                    : null;
            UUID toUserId = proposal.getToProfile() != null && proposal.getToProfile().getUserAccount() != null
                    ? proposal.getToProfile().getUserAccount().getId()
                    : null;

            MatchInterestPair mutualPair = (proposal.getFromProfile() != null && proposal.getToProfile() != null)
                    ? pairByKey.get(CanonicalPairKey.pairKey(proposal.getFromProfile().getId(), proposal.getToProfile().getId()))
                    : null;

            boolean fromAuthorized = familyConsentService != null
                    && proposal.getFromProfile() != null && proposal.getToProfile() != null
                    && familyConsentService.hasActiveAuthorizationForPair(proposal.getFromProfile(), proposal.getToProfile().getId());
            boolean toAuthorized = familyConsentService != null
                    && proposal.getFromProfile() != null && proposal.getToProfile() != null
                    && familyConsentService.hasActiveAuthorizationForPair(proposal.getToProfile(), proposal.getFromProfile().getId());
            String fromMode = familyConsentService != null
                    && proposal.getFromProfile() != null && proposal.getToProfile() != null
                    ? familyConsentService.findLatestActiveAuthorizationForPair(proposal.getFromProfile().getId(), proposal.getToProfile().getId())
                            .map(a -> a.getVerificationMode().name()).orElse(null)
                    : null;
            String toMode = familyConsentService != null
                    && proposal.getFromProfile() != null && proposal.getToProfile() != null
                    ? familyConsentService.findLatestActiveAuthorizationForPair(proposal.getToProfile().getId(), proposal.getFromProfile().getId())
                            .map(a -> a.getVerificationMode().name()).orElse(null)
                    : null;
            boolean consentWithdrawn = familyConsentService != null
                    && proposal.getFromProfile() != null && proposal.getToProfile() != null
                    && (familyConsentService.isConsentWithdrawnBetween(proposal.getFromProfile().getId(), proposal.getToProfile().getId())
                    || familyConsentService.isConsentWithdrawnForProfile(proposal.getFromProfile())
                    || familyConsentService.isConsentWithdrawnForProfile(proposal.getToProfile()));

            RelationshipMilestoneState milestoneState = milestoneByProposal.get(proposal.getId());
            RelationshipStageResolver.ResolvedStage resolvedStage = relationshipMilestoneService != null
                    ? relationshipMilestoneService.resolveSummaryStage(proposal, milestoneState, consentWithdrawn, false, null)
                    : null;
            ProposalLifecyclePhaseView phaseView = phaseByProposal.get(proposal.getId());

            FamilyChatRoom chatRoom = hideChatMonitorForOps ? null : chatRoomByProposal.get(proposal.getId());
            List<String> recIssues = issuesByProposal.getOrDefault(proposal.getId(), List.of());
            if (chatRoom == null && recIssues.isEmpty()) {
                return mapper.toResponse(
                        proposal,
                        fromUserId != null ? parentByUserId.get(fromUserId) : null,
                        toUserId != null ? parentByUserId.get(toUserId) : null,
                        latestFollowUpByProposal.get(proposal.getId()),
                        latestNoteByProposal.get(proposal.getId()),
                        fromUserId != null ? subscriptionByUserId.get(fromUserId) : null,
                        mutualPair,
                        fromAuthorized,
                        toAuthorized,
                        fromMode,
                        toMode,
                        consentWithdrawn,
                        milestoneState,
                        resolvedStage,
                        phaseView
                );
            }
            if (recIssues.isEmpty()) {
                return mapper.toResponse(
                        proposal,
                        fromUserId != null ? parentByUserId.get(fromUserId) : null,
                        toUserId != null ? parentByUserId.get(toUserId) : null,
                        latestFollowUpByProposal.get(proposal.getId()),
                        latestNoteByProposal.get(proposal.getId()),
                        fromUserId != null ? subscriptionByUserId.get(fromUserId) : null,
                        mutualPair,
                        fromAuthorized,
                        toAuthorized,
                        fromMode,
                        toMode,
                        consentWithdrawn,
                        milestoneState,
                        resolvedStage,
                        phaseView,
                        chatRoom
                );
            }
            return mapper.toResponse(
                    proposal,
                    fromUserId != null ? parentByUserId.get(fromUserId) : null,
                    toUserId != null ? parentByUserId.get(toUserId) : null,
                    latestFollowUpByProposal.get(proposal.getId()),
                    latestNoteByProposal.get(proposal.getId()),
                    fromUserId != null ? subscriptionByUserId.get(fromUserId) : null,
                    mutualPair,
                    fromAuthorized,
                    toAuthorized,
                    fromMode,
                    toMode,
                    consentWithdrawn,
                    milestoneState,
                    resolvedStage,
                    phaseView,
                    chatRoom,
                    recIssues
            );
        }).toList();
    }

    private RishtaPipelineItemResponse mapProposal(Proposal proposal) {
        return mapProposalsBatch(List.of(proposal)).get(0);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isBlank();
    }

    @Transactional(readOnly = true)
    public RishtaPipelineSummaryResponse getSummary(
            LocalDate fromDate,
            LocalDate toDate,
            UUID crmEmployeeId
    ) {
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        boolean isAdmin = permissionService.isPortfolioWideViewer(employee);

        UUID scopedAgentEmployeeId = isAdmin ? null : employee.getId();
        UUID effectiveCrmEmployeeId = isAdmin ? crmEmployeeId : null;

        Instant from = fromDate != null
                ? fromDate.atStartOfDay(ZoneId.systemDefault()).toInstant()
                : null;

        Instant to = toDate != null
                ? toDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
                : null;

        var filter = stageQuery(List.of(), scopedAgentEmployeeId, effectiveCrmEmployeeId, from, to);
        var buckets = pipelineQueryRepository.summarize(filter);
        long total = buckets.stream().mapToLong(RishtaPipelineQueryRepository.SummaryBucket::count).sum();

        long activePhaseCount = 0;
        long pausedPhaseCount = 0;
        long confirmedPhaseCount = 0;
        long closedPhaseCount = 0;
        long sent = 0;
        long viewed = 0;
        long interested = 0;
        long discussion = 0;
        long accepted = 0;
        long notInterested = 0;
        long rejected = 0;
        long closed = 0;
        var activeOnlyFilter = stageQuery(List.of(), scopedAgentEmployeeId, effectiveCrmEmployeeId, from, to,
                RishtaLifecyclePhase.ACTIVE, false);
        long overdue = pipelineQueryRepository.countOverdue(activeOnlyFilter, Instant.now());
        long nikahScheduled = 0;
        long nikahVerificationPending = 0;
        long engagementFixed = 0;
        long unassignedCount = 0;
        long successfullyCompleted = 0;
        long brokenCancelled = 0;

        for (var bucket : buckets) {
            long count = bucket.count();
            if (bucket.unassigned() && bucket.lifecyclePhase() != RishtaLifecyclePhase.CLOSED && !bucket.paused()) {
                unassignedCount += count;
            }
            if (bucket.lifecyclePhase() == RishtaLifecyclePhase.ACTIVE) {
                if (bucket.paused()) {
                    pausedPhaseCount += count;
                } else {
                    activePhaseCount += count;
                }
            } else if (bucket.lifecyclePhase() == RishtaLifecyclePhase.CONFIRMED) {
                confirmedPhaseCount += count;
            } else if (bucket.lifecyclePhase() == RishtaLifecyclePhase.CLOSED) {
                closedPhaseCount += count;
            }

            switch (stageResolver.resolve(bucket.status())) {
                case SENT -> sent += count;
                case VIEWED -> viewed += count;
                case INTERESTED -> interested += count;
                case DISCUSSION -> discussion += count;
                case ACCEPTED -> accepted += count;
                case NOT_INTERESTED -> notInterested += count;
                case REJECTED -> rejected += count;
                case CLOSED -> closed += count;
            }

            var outcome = bucket.outcome();
            var nikahState = bucket.nikahState();
            var verification = bucket.verification();
            if (bucket.lifecyclePhase() == RishtaLifecyclePhase.CLOSED) {
                if (outcome == RelationshipOutcome.SUCCESSFULLY_COMPLETED
                        && verification == NikahVerificationStatus.VERIFIED && bucket.verifiedAtRecorded()) {
                    successfullyCompleted += count;
                } else {
                    brokenCancelled += count;
                }
            } else if (bucket.lifecyclePhase() == RishtaLifecyclePhase.CONFIRMED) {
                if (outcome == RelationshipOutcome.ACTIVE && bucket.engagementState() == EngagementState.ENGAGEMENT_DATE_FIXED) {
                    engagementFixed += count;
                }
                if (nikahState == NikahState.NIKAH_PROPOSED
                        || nikahState == NikahState.NIKAH_CONFIRMATION_PENDING
                        || nikahState == NikahState.NIKAH_DATE_FIXED
                        || nikahState == NikahState.NIKAH_POSTPONED) {
                    nikahScheduled += count;
                }
                if (nikahState == NikahState.NIKAH_VERIFICATION_PENDING
                        || verification == NikahVerificationStatus.PENDING_REVIEW) {
                    nikahVerificationPending += count;
                }
            }
        }

        BigDecimal conversionRate = total == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(confirmedPhaseCount + successfullyCompleted)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);

        BigDecimal interestRate = total == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(interested + discussion + accepted)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);

        return RishtaPipelineSummaryResponse.builder()
                .total(total)
                .activePhaseCount(activePhaseCount)
                .pausedPhaseCount(pausedPhaseCount)
                .confirmedPhaseCount(confirmedPhaseCount)
                .closedPhaseCount(closedPhaseCount)
                .sent(sent)
                .viewed(viewed)
                .interested(interested)
                .discussion(discussion)
                .accepted(accepted)
                .notInterested(notInterested)
                .rejected(rejected)
                .closed(closed)
                .overdue(overdue)
                .nikahScheduled(nikahScheduled)
                .nikahVerificationPending(nikahVerificationPending)
                .engagementFixed(engagementFixed)
                .unassignedCount(unassignedCount)
                .successfullyCompleted(successfullyCompleted)
                .brokenCancelled(brokenCancelled)
                .conversionRate(conversionRate)
                .interestRate(interestRate)
                .build();
    }

    @Transactional(readOnly = true)
    public RishtaPipelineKanbanResponse getKanban(
            LocalDate fromDate,
            LocalDate toDate,
            UUID crmEmployeeId
    ) {
        return getKanban(fromDate, toDate, crmEmployeeId, null, null);
    }

    @Transactional(readOnly = true)
    public RishtaPipelineKanbanResponse getKanban(
            LocalDate fromDate,
            LocalDate toDate,
            UUID crmEmployeeId,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly
    ) {
        return getKanban(
                null, null, null, null, null, crmEmployeeId,
                null, null, null, null, null, null, null,
                null, null, null, fromDate, toDate, null,
                phase, pausedOnly, 0, 20, null
        );
    }

    @Transactional(readOnly = true)
    public RishtaPipelineKanbanResponse getKanban(
            String search,
            RishtaPipelineStage stageFilter,
            ProposalStatus statusFilter,
            MilestonePipelineFilter milestoneFilter,
            ProposalSourceType sourceType,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            Boolean needsReconciliationOnly,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly,
            int columnPage,
            int columnSize,
            RishtaPipelineStage targetStage
    ) {
        if (phase == RishtaLifecyclePhase.MATCHING) {
            return RishtaPipelineKanbanResponse.builder().columns(List.of()).build();
        }

        int safeColPage = Math.max(columnPage, 0);
        int safeColSize = Math.min(Math.max(columnSize, 1), MAX_KANBAN_COLUMN_SIZE);
        Boolean effectivePausedOnly = (phase == RishtaLifecyclePhase.ACTIVE && pausedOnly == null)
                ? Boolean.FALSE
                : pausedOnly;

        RishtaPipelineQueryRepository.PipelineQueryFilter baseFilter = buildPipelineFilter(
                search, stageFilter, statusFilter, crmEmployeeId, fromProfileId, toProfileId,
                district, side, planCode, paymentStatus, subscriptionStatus,
                overdueOnly, unassignedOnly, needsReconciliationOnly,
                sourceType, fromDate, toDate,
                !isBlank(sort) ? sort : "kanbanActivityAt,desc",
                milestoneFilter, phase, effectivePausedOnly
        );
        if (baseFilter == null) {
            return RishtaPipelineKanbanResponse.builder().columns(List.of()).build();
        }

        List<RishtaPipelineStage> targetStages = resolveKanbanStagesForPhase(phase).stream()
                .filter(s -> targetStage == null || s == targetStage)
                .filter(s -> stageFilter == null || s == stageFilter)
                .toList();

        List<RishtaPipelineKanbanColumnResponse> columns = targetStages.stream()
                .map(columnStage -> {
                    List<ProposalStatus> columnStatuses = stageResolver.toProposalStatuses(columnStage);
                    if (baseFilter.statuses() != null && !baseFilter.statuses().isEmpty()) {
                        columnStatuses = columnStatuses.stream()
                                .filter(baseFilter.statuses()::contains)
                                .toList();
                    }
                    if (columnStatuses.isEmpty()) {
                        return buildKanbanColumn(columnStage, Page.empty(PageRequest.of(safeColPage, safeColSize)));
                    }
                    var columnFilter = new RishtaPipelineQueryRepository.PipelineQueryFilter(
                            baseFilter.search(),
                            columnStatuses,
                            baseFilter.scopedAgentEmployeeId(),
                            baseFilter.crmEmployeeId(),
                            baseFilter.unassignedOnly(),
                            baseFilter.sourceType(),
                            baseFilter.fromProfileId(),
                            baseFilter.toProfileId(),
                            baseFilter.district(),
                            baseFilter.side(),
                            baseFilter.planCode(),
                            baseFilter.paymentStatus(),
                            baseFilter.subscriptionStatus(),
                            baseFilter.overdueOnly(),
                            baseFilter.fromDate(),
                            baseFilter.toDate(),
                            baseFilter.sort(),
                            baseFilter.milestoneFilter(),
                            baseFilter.phase(),
                            baseFilter.pausedOnly(),
                            baseFilter.needsReconciliationOnly(),
                            baseFilter.flaggedProposalIds()
                    );
                    return buildKanbanColumn(columnStage, pipelineQueryRepository.search(columnFilter, PageRequest.of(safeColPage, safeColSize)));
                })
                .toList();

        return RishtaPipelineKanbanResponse.builder()
                .columns(columns)
                .build();
    }

    private List<RishtaPipelineStage> resolveKanbanStagesForPhase(RishtaLifecyclePhase phase) {
        if (phase == null) {
            return List.of(RishtaPipelineStage.values());
        }
        return switch (phase) {
            case MATCHING -> List.of();
            case ACTIVE -> List.of(
                    RishtaPipelineStage.SENT,
                    RishtaPipelineStage.VIEWED,
                    RishtaPipelineStage.INTERESTED,
                    RishtaPipelineStage.DISCUSSION
            );
            case CONFIRMED -> List.of(RishtaPipelineStage.ACCEPTED);
            case CLOSED -> List.of(
                    RishtaPipelineStage.NOT_INTERESTED,
                    RishtaPipelineStage.REJECTED,
                    RishtaPipelineStage.CLOSED
            );
        };
    }

    private RishtaPipelineKanbanColumnResponse buildKanbanColumn(
            RishtaPipelineStage stage,
            Page<Proposal> proposals
    ) {
        List<RishtaPipelineItemResponse> stageItems =
                mapProposalsBatch(proposals.getContent());

        return RishtaPipelineKanbanColumnResponse.builder()
                .stage(stage)
                .label(stageResolver.label(stage))
                .count(proposals.getTotalElements())
                .page(proposals.getNumber())
                .size(proposals.getSize())
                .totalElements(proposals.getTotalElements())
                .hasMore(proposals.hasNext())
                .items(stageItems)
                .build();
    }

    private RishtaPipelineQueryRepository.PipelineQueryFilter stageQuery(
            List<ProposalStatus> statuses, UUID scopedAgent, UUID employee, Instant from, Instant to
    ) {
        return stageQuery(statuses, scopedAgent, employee, from, to, null, null);
    }

    private RishtaPipelineQueryRepository.PipelineQueryFilter stageQuery(
            List<ProposalStatus> statuses, UUID scopedAgent, UUID employee, Instant from, Instant to,
            RishtaLifecyclePhase phase, Boolean pausedOnly
    ) {
        return new RishtaPipelineQueryRepository.PipelineQueryFilter(
                null, statuses, scopedAgent, employee, null, null, null, null, null, null,
                null, null, null, null, from, to, "kanbanActivityAt,desc", null, phase, pausedOnly);
    }

    @Transactional
    public RishtaPipelineStageUpdateResponse updateStage(
            UUID proposalId,
            UpdateRishtaPipelineStageRequest request
    ) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        permissionService.assertCanUpdateProposal(proposal);
        EmployeeAccount actor = permissionService.getCurrentEmployee();

        ProposalLifecycleService.TransitionResult result = proposalLifecycleService.applyTransition(
                proposal,
                ProposalLifecycleService.TransitionCommand.builder()
                        .proposalId(proposalId)
                        .targetStatus(request.getStatus())
                        .note(request.getNote())
                        .actorType(LifecycleActorType.EMPLOYEE)
                        .actorEmployee(actor)
                        .actorDisplayName(actor.getFullName())
                        .pipelineContext(true)
                        .syncLinkedRishtaRequest(true)
                        .recipientWaliAuthorizationConfirmed(request.getRecipientWaliAuthorizationConfirmed())
                        .recipientGuardianName(request.getRecipientGuardianName())
                        .recipientGuardianRelation(request.getRecipientGuardianRelation())
                        .recipientAuthorizationSource(request.getRecipientAuthorizationSource())
                        .recipientEvidenceReference(request.getRecipientEvidenceReference())
                        .recipientConsentScope(request.getRecipientConsentScope())
                        .superAdminOverrideLock(request.isSuperAdminOverrideLock())
                        .lockOverrideReason(request.getLockOverrideReason())
                        .build()
        );

        Proposal saved = result.proposal();

        if (!result.idempotentReplay()) {
            if (!isBlank(request.getNote())) {
                createPipelineNote(saved, request.getNote());
            }

            if (request.getNextFollowUpAt() != null) {
                createProposalFollowUp(saved, request.getNextFollowUpAt(), request.getNote());
            }
        }

        var stage = stageResolver.resolve(saved.getStatus());

        return RishtaPipelineStageUpdateResponse.builder()
                .proposalId(saved.getId())
                .status(saved.getStatus())
                .pipelineStage(stage)
                .pipelineStageLabel(stageResolver.label(stage))
                .lastStatusAt(saved.getLastStatusAt() != null ? saved.getLastStatusAt() : saved.getUpdatedAt())
                .nextFollowUpAt(request.getNextFollowUpAt())
                .idempotentReplay(result.idempotentReplay())
                .allowedNextStatuses(transitionPolicy.allowedTargets(saved.getStatus()))
                .terminal(transitionPolicy.isTerminal(saved.getStatus()))
                .build();
    }

    private RishtaPipelineNote createPipelineNote(
            Proposal proposal,
            String noteText
    ) {
        if (isBlank(noteText)) {
            throw new IllegalArgumentException("Note cannot be empty");
        }

        EmployeeAccount employee =
                permissionService.getCurrentEmployee();

        RishtaPipelineNote note = new RishtaPipelineNote();
        note.setProposal(proposal);
        note.setNote(noteText.trim());
        note.setCreatedByEmployee(employee);
        note.setCreatedByName(employee != null ? employee.getFullName() : "System");

        return noteRepository.save(note);
    }

    private void createProposalFollowUp(
            Proposal proposal,
            Instant nextFollowUpAt,
            String note
    ) {
        EmployeeAccount employee =
                permissionService.getCurrentEmployee();

        CrmCase crmCase = ensurePrimaryCaseForProposal(
                proposal,
                employee,
                "PIPELINE_STAGE_FOLLOW_UP",
                "Primary CRM case auto-linked on pipeline stage follow-up"
        );

        CrmFollowUp followUp = new CrmFollowUp();
        followUp.setCrmCase(crmCase);
        followUp.setProposal(proposal);
        followUp.setAssignedEmployee(
                crmCase.getAssignedEmployee() != null
                        ? crmCase.getAssignedEmployee()
                        : employee
        );
        followUp.setScheduledAt(nextFollowUpAt);
        followUp.setStatus(CrmFollowUpStatus.SCHEDULED);
        followUp.setChannel(CrmFollowUpChannel.PHONE);
        followUp.setPurpose(
                !isBlank(note)
                        ? note
                        : "Pipeline follow-up"
        );

        crmFollowUpRepository.save(followUp);

        crmCase.setNextFollowUpAt(nextFollowUpAt);
    }

    @Transactional
    public RishtaPipelineNoteResponse addNote(
            UUID proposalId,
            AddRishtaPipelineNoteRequest request
    ) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        permissionService.assertCanUpdateProposal(proposal);

        RishtaPipelineNote saved = createPipelineNote(
                proposal,
                request.getNote()
        );

        createSimplePipelineTimelineEvent(
                proposal,
                CrmTimelineEventType.PIPELINE_NOTE_ADDED,
                "Pipeline note added",
                saved.getNote()
        );

        auditLogService.record(
                AuditAction.PIPELINE_NOTE_ADDED,
                AuditEntityType.PROPOSAL,
                proposal.getId(),
                "Pipeline note added"
        );


        return RishtaPipelineNoteResponse.builder()
                .noteId(saved.getId())
                .proposalId(proposal.getId())
                .note(saved.getNote())
                .createdByName(saved.getCreatedByName())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Transactional
    public PipelineFollowUpResponse createFollowUp(
            UUID proposalId,
            CreatePipelineFollowUpRequest request
    ) {

        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        permissionService.assertCanUpdateProposal(proposal);

        if (proposal.isPaused()) {
            throw new LifecycleConflictException(
                    "PROPOSAL_PAUSED",
                    "Cannot schedule follow-up on a paused proposal. Resume or cancel it first."
            );
        }

        EmployeeAccount employee =
                permissionService.getCurrentEmployee();

        CrmCase crmCase = ensurePrimaryCaseForProposal(
                proposal,
                employee,
                "PIPELINE_FOLLOW_UP",
                "Primary CRM case auto-linked on pipeline follow-up"
        );

        CrmFollowUp followUp = new CrmFollowUp();

        followUp.setCrmCase(crmCase);

        followUp.setProposal(proposal);

        followUp.setAssignedEmployee(
                crmCase.getAssignedEmployee() != null
                        ? crmCase.getAssignedEmployee()
                        : employee
        );

        followUp.setScheduledAt(request.getScheduledAt());

        followUp.setStatus(CrmFollowUpStatus.SCHEDULED);

        followUp.setChannel(request.getChannel());

        followUp.setPurpose(
                !isBlank(request.getPurpose())
                        ? request.getPurpose().trim()
                        : "Pipeline follow-up"
        );

        CrmFollowUp saved =
                crmFollowUpRepository.save(followUp);

        proposal.getCrmCase()
                .setNextFollowUpAt(request.getScheduledAt());

        createSimplePipelineTimelineEvent(
                proposal,
                CrmTimelineEventType.PIPELINE_FOLLOW_UP_SCHEDULED,
                "Pipeline follow-up scheduled",
                "Follow-up scheduled at " + request.getScheduledAt()
        );

        auditLogService.record(
                AuditAction.PIPELINE_FOLLOW_UP_SCHEDULED,
                AuditEntityType.PROPOSAL,
                proposal.getId(),
                "Pipeline follow-up scheduled"
        );

        return PipelineFollowUpResponse.builder()
                .followUpId(saved.getId())
                .proposalId(proposal.getId())
                .crmCaseId(crmCase.getId())
                .scheduledAt(saved.getScheduledAt())
                .channel(saved.getChannel())
                .status(saved.getStatus())
                .purpose(saved.getPurpose())
                .assignedEmployeeId(
                        saved.getAssignedEmployee() != null
                                ? saved.getAssignedEmployee().getId()
                                : null
                )
                .assignedEmployeeName(
                        saved.getAssignedEmployee() != null
                                ? saved.getAssignedEmployee().getFullName()
                                : null
                )
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Transactional
    public RishtaPipelineItemResponse assignOwner(UUID proposalId, AssignPipelineOwnerRequest request) {
        Proposal proposal = proposalRepository.findByIdForUpdate(proposalId)
                .or(() -> proposalRepository.findById(proposalId))
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        EmployeeAccount actor = permissionService.getCurrentEmployee();
        UUID requestedEmployeeId = request != null ? request.getAssignedEmployeeId() : null;
        permissionService.assertCanAssignProposal(proposal, requestedEmployeeId);

        UUID targetId = requestedEmployeeId != null ? requestedEmployeeId : actor.getId();
        EmployeeAccount targetOwner = targetId.equals(actor.getId())
                ? actor
                : (employeeAccountRepository != null
                        ? employeeAccountRepository.findById(targetId)
                                .orElseThrow(() -> new EntityNotFoundException("Target employee not found"))
                        : null);
        if (targetOwner == null || targetOwner.getDeletedAt() != null || targetOwner.getStatus() != EmployeeStatus.ACTIVE) {
            throw new IllegalArgumentException("Target owner must be an active employee");
        }
        if (targetOwner.getRole() != EmployeeRole.CRM_AGENT
                && targetOwner.getRole() != EmployeeRole.ADMIN
                && targetOwner.getRole() != EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Target owner must have CRM_AGENT, ADMIN, or SUPER_ADMIN role");
        }

        boolean claimOnly = actor.getRole() == EmployeeRole.CRM_AGENT;
        if (crmCaseHandoffService != null) {
            crmCaseHandoffService.assignProposalOwner(
                    proposal,
                    targetOwner,
                    actor,
                    request != null ? request.getNote() : null,
                    claimOnly
            );
        } else if (proposal.getCrmCase() != null) {
            proposal.getCrmCase().setAssignedEmployee(targetOwner);
        }

        proposal.setLastUpdatedByEmployee(actor);
        proposal.setLastUpdatedByName(actor.getFullName());
        proposal.setLastUpdatedByActorType(LifecycleActorType.EMPLOYEE);
        proposal.setLastUpdatedAt(Instant.now());
        Proposal saved = proposalRepository.saveAndFlush(proposal);
        return mapProposal(saved);
    }

    @Transactional
    public LegacyCaseBackfillResponse backfillLegacyPrimaryCases(LegacyCaseBackfillRequest request) {
        if (crmCaseHandoffService == null) {
            throw new IllegalStateException("CRM case handoff service unavailable");
        }
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only Admin or Super Admin can run legacy CRM case backfill");
        }
        LegacyCaseBackfillRequest safe = request != null ? request : new LegacyCaseBackfillRequest();
        return crmCaseHandoffService.backfillLegacyProposalsWithoutCrmCase(
                safe.isDryRun(),
                safe.isAutoAssign(),
                safe.getLimit(),
                actor
        );
    }

    private CrmCase ensurePrimaryCaseForProposal(
            Proposal proposal,
            EmployeeAccount actor,
            String source,
            String summary
    ) {
        if (proposal.getCrmCase() != null) {
            return proposal.getCrmCase();
        }
        if (crmCaseHandoffService == null) {
            throw new IllegalStateException("CRM case handoff service unavailable");
        }
        EmployeeAccount preferredOwner = actor != null && actor.getRole() == EmployeeRole.CRM_AGENT ? actor : null;
        CrmCase crmCase = crmCaseHandoffService.ensurePrimaryCaseForProposal(
                proposal,
                preferredOwner,
                actor,
                true,
                source,
                summary
        );
        proposalRepository.saveAndFlush(proposal);
        return crmCase;
    }

    @Transactional(readOnly = true)
    public RishtaPipelineDetailResponse getPipelineDetail(UUID proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        permissionService.assertCanViewProposal(proposal);
        EmployeeAccount viewer = permissionService.getCurrentEmployee();

        RishtaPipelineItemResponse pipeline = mapProposal(proposal);

        SubscriptionResponse subscription = null;

        if (proposal.getFromProfile() != null
                && proposal.getFromProfile().getUserAccount() != null) {
            UUID fromUserId = proposal.getFromProfile().getUserAccount().getId();
            if (viewer != null && permissionService.isOpsManager(viewer)) {
                subscription = familySubscriptionRepository
                        .findTopByUserAccountIdAndCurrentSubscriptionTrueOrderByCreatedAtDesc(fromUserId)
                        .map(fs -> SubscriptionResponse.builder()
                                .subscriptionId(fs.getId())
                                .businessId(fs.getBusinessId())
                                .userId(fromUserId)
                                .profileId(fs.getUserProfile() != null ? fs.getUserProfile().getId() : null)
                                .planCode(fs.getPlanCode())
                                .planName(fs.getPlanName())
                                .amount(fs.getAmount())
                                .currency(fs.getCurrency())
                                .subscriptionStatus(fs.getSubscriptionStatus())
                                .paymentStatus(fs.getPaymentStatus())
                                .startAt(fs.getStartAt())
                                .endAt(fs.getEndAt())
                                .assignedByName(fs.getAssignedByName())
                                .build())
                        .orElse(null);
            } else {
                subscription = revenueService
                        .getFamilySubscription(fromUserId)
                        .getCurrentSubscription();
            }
        }

        MutualInterestPairResponse mutualInterest = (mutualInterestService != null
                && proposal.getFromProfile() != null && proposal.getToProfile() != null)
                ? mutualInterestService.getAdminPairView(proposal.getFromProfile().getId(), proposal.getToProfile().getId())
                : null;

        AdminRelationshipMilestoneResponse milestones = relationshipMilestoneService != null
                ? relationshipMilestoneService.getAdminView(proposalId)
                : null;

        return RishtaPipelineDetailResponse.builder()
                .pipeline(pipeline)
                .proposal(toProposalResponse(proposal))
                .statusHistory(getStatusHistory(proposalId))
                .timeline(getTimeline(proposal))
                .subscription(subscription)
                .notes(getProposalNotes(proposalId))
                .followUps(getProposalFollowUps(proposalId))
                .mutualInterest(mutualInterest)
                .milestones(milestones)
                .build();
    }

    private List<RishtaPipelineNoteResponse> getProposalNotes(UUID proposalId) {
        return noteRepository.findByProposalIdOrderByCreatedAtDesc(proposalId)
                .stream()
                .map(note -> RishtaPipelineNoteResponse.builder()
                        .noteId(note.getId())
                        .proposalId(note.getProposal().getId())
                        .note(note.getNote())
                        .createdByName(note.getCreatedByName())
                        .createdAt(note.getCreatedAt())
                        .build())
                .toList();
    }

    private List<PipelineFollowUpResponse> getProposalFollowUps(UUID proposalId) {
        return crmFollowUpRepository.findByProposal_IdOrderByScheduledAtDesc(proposalId)
                .stream()
                .map(followUp -> PipelineFollowUpResponse.builder()
                        .followUpId(followUp.getId())
                        .proposalId(proposalId)
                        .crmCaseId(followUp.getCrmCase() != null
                                ? followUp.getCrmCase().getId()
                                : null)
                        .scheduledAt(followUp.getScheduledAt())
                        .channel(followUp.getChannel())
                        .status(followUp.getStatus())
                        .purpose(followUp.getPurpose())
                        .assignedEmployeeId(followUp.getAssignedEmployee() != null
                                ? followUp.getAssignedEmployee().getId()
                                : null)
                        .assignedEmployeeName(followUp.getAssignedEmployee() != null
                                ? followUp.getAssignedEmployee().getFullName()
                                : null)
                        .createdAt(followUp.getCreatedAt())
                        .build())
                .toList();
    }

    private ProposalResponse toProposalResponse(Proposal proposal) {
        return ProposalResponse.builder()
                .proposalId(proposal.getId())
                .businessId(proposal.getBusinessId())
                .proposalBusinessId(proposal.getBusinessId())
                .fromProfileId(proposal.getFromProfile() != null
                        ? proposal.getFromProfile().getId()
                        : null)
                .fromProfileBusinessId(proposal.getFromProfile() != null
                        ? proposal.getFromProfile().getDisplayId()
                        : null)
                .toProfileId(proposal.getToProfile() != null
                        ? proposal.getToProfile().getId()
                        : null)
                .toProfileBusinessId(proposal.getToProfile() != null
                        ? proposal.getToProfile().getDisplayId()
                        : null)
                .crmCaseId(proposal.getCrmCase() != null
                        ? proposal.getCrmCase().getId()
                        : null)
                .crmCaseBusinessId(proposal.getCrmCase() != null
                        ? proposal.getCrmCase().getBusinessId()
                        : null)
                .rishtaRequestId(proposal.getRishtaRequest() != null
                        ? proposal.getRishtaRequest().getId()
                        : null)
                .rishtaRequestBusinessId(proposal.getRishtaRequest() != null
                        ? proposal.getRishtaRequest().getBusinessId()
                        : null)
                .status(proposal.getStatus())
                .dispatchChannel(proposal.getDispatchChannel())
                .sourceType(proposal.getSourceType())
                .note(proposal.getNote())
                .matchScore(proposal.getMatchScore())
                .shareProfilePhoto(proposal.isShareProfilePhoto())
                .dispatchedByName(proposal.getDispatchedByName())
                .dispatchedAt(proposal.getDispatchedAt())
                .lastUpdatedByActorType(proposal.getLastUpdatedByActorType())
                .lastUpdatedByName(proposal.getLastUpdatedByName())
                .lastUpdatedAt(proposal.getLastUpdatedAt() != null ? proposal.getLastUpdatedAt() : proposal.getUpdatedAt())
                .allowedNextStatuses(transitionPolicy.allowedTargets(proposal.getStatus()))
                .terminal(transitionPolicy.isTerminal(proposal.getStatus()))
                .build();
    }

    private List<ProposalStatusHistoryResponse> getStatusHistory(UUID proposalId) {
        return proposalStatusHistoryRepository
                .findByProposal_IdOrderByCreatedAtDesc(proposalId)
                .stream()
                .map(history -> ProposalStatusHistoryResponse.builder()
                        .status(history.getStatus())
                        .note(history.getNote())
                        .actorName(history.getActorName())
                        .actorType(history.getActorType())
                        .createdAt(history.getCreatedAt())
                        .build())
                .toList();
    }


    private List<PipelineTimelineResponse> getTimeline(Proposal proposal) {

        if (proposal.getCrmCase() == null) {
            return List.of();
        }

        return crmTimelineRepository
                .findByCrmCase_IdOrderByCreatedAtDesc(
                        proposal.getCrmCase().getId()
                )
                .stream()
                .map(timeline -> PipelineTimelineResponse.builder()
                        .timelineId(timeline.getId())
                        .eventType(
                                timeline.getEventType() != null
                                        ? timeline.getEventType().name()
                                        : null
                        )
                        .title(timeline.getTitle())
                        .description(timeline.getDescription())
                        .actorName(timeline.getActorName())
                        .createdAt(timeline.getCreatedAt())
                        .build())
                .toList();
    }

    private void createProposalStatusHistory(
            Proposal proposal,
            ProposalStatus status,
            String note
    ) {
        EmployeeAccount employee = permissionService.getCurrentEmployee();

        ProposalStatusHistory history = new ProposalStatusHistory();
        history.setProposal(proposal);
        history.setStatus(status);
        history.setNote(!isBlank(note) ? note.trim() : "Pipeline status changed");
        history.setActorEmployee(employee);
        history.setActorName(employee != null ? employee.getFullName() : "System");

        proposalStatusHistoryRepository.save(history);
    }

    private void createPipelineTimelineEvent(
            Proposal proposal,
            ProposalStatus oldStatus,
            ProposalStatus newStatus,
            String note
    ) {
        if (proposal.getCrmCase() == null) {
            return;
        }

        EmployeeAccount employee = permissionService.getCurrentEmployee();

        RishtaPipelineStage stage = stageResolver.resolve(newStatus);

        CrmCaseTimeline timeline = new CrmCaseTimeline();
        timeline.setCrmCase(proposal.getCrmCase());
        timeline.setEventType(resolveTimelineEventType(newStatus));
        timeline.setTitle("Pipeline stage changed");
        timeline.setDescription(
                "Pipeline changed from "
                        + (oldStatus != null ? oldStatus.name() : "NONE")
                        + " to "
                        + newStatus.name()
                        + (!isBlank(note) ? ". Note: " + note.trim() : "")
        );
        timeline.setActorName(employee != null ? employee.getFullName() : "System");
        timeline.setOldValue(oldStatus != null ? oldStatus.name() : null);
        timeline.setNewValue(newStatus.name());

        crmCaseTimelineRepository.save(timeline);
    }


    private CrmTimelineEventType resolveTimelineEventType(ProposalStatus status) {
        if (status == ProposalStatus.ACCEPTED) {
            return CrmTimelineEventType.PIPELINE_ACCEPTED;
        }

        if (status == ProposalStatus.REJECTED || status == ProposalStatus.NOT_INTERESTED) {
            return CrmTimelineEventType.PIPELINE_REJECTED;
        }

        if (status == ProposalStatus.CANCELLED || status == ProposalStatus.EXPIRED) {
            return CrmTimelineEventType.PIPELINE_CLOSED;
        }

        return CrmTimelineEventType.PIPELINE_STAGE_CHANGED;
    }

    private void createPipelineAuditEvent(
            Proposal proposal,
            ProposalStatus oldStatus,
            ProposalStatus newStatus
    ) {
        AuditAction action = resolveAuditAction(newStatus);

        auditLogService.record(
                action,
                AuditEntityType.PROPOSAL,
                proposal.getId(),
                "Pipeline status changed from "
                        + (oldStatus != null ? oldStatus.name() : "NONE")
                        + " to "
                        + newStatus.name()
        );
    }

    private AuditAction resolveAuditAction(ProposalStatus status) {
        if (status == ProposalStatus.ACCEPTED) {
            return AuditAction.PIPELINE_ACCEPTED;
        }

        if (status == ProposalStatus.REJECTED || status == ProposalStatus.NOT_INTERESTED) {
            return AuditAction.PIPELINE_REJECTED;
        }

        if (status == ProposalStatus.CANCELLED || status == ProposalStatus.EXPIRED) {
            return AuditAction.PIPELINE_CLOSED;
        }

        return AuditAction.PIPELINE_STAGE_CHANGED;
    }

    private void createSimplePipelineTimelineEvent(
            Proposal proposal,
            CrmTimelineEventType eventType,
            String title,
            String description
    ) {
        if (proposal.getCrmCase() == null) {
            return;
        }

        EmployeeAccount employee = permissionService.getCurrentEmployee();

        CrmCaseTimeline timeline = new CrmCaseTimeline();
        timeline.setCrmCase(proposal.getCrmCase());
        timeline.setEventType(eventType);
        timeline.setTitle(title);
        timeline.setDescription(description);
        timeline.setActorName(employee != null ? employee.getFullName() : "System");

        crmCaseTimelineRepository.save(timeline);
    }

    @Transactional
    public RishtaPipelineItemResponse resumePausedProposal(UUID proposalId, ResumePausedProposalRequest request) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));
        permissionService.assertCanUpdateProposal(proposal);
        if (profileAvailabilityService == null) {
            throw new IllegalStateException("ProfileAvailabilityService is not available");
        }
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        Proposal saved = profileAvailabilityService.resumePausedProposal(
                proposal,
                actor,
                request != null ? request.getNote() : null
        );
        return mapProposal(saved);
    }

    @Transactional
    public ConfirmationLockBackfillResponse backfillConfirmationLocks(ConfirmationLockBackfillRequest request) {
        if (profileAvailabilityService == null) {
            throw new IllegalStateException("ProfileAvailabilityService is not available");
        }
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        return profileAvailabilityService.backfillConfirmationLocks(request, actor);
    }

    @Transactional
    public RishtaRequestResponse resumePausedRishtaRequest(UUID requestId, ResumePausedProposalRequest request) {
        if (rishtaRequestRepository == null || profileAvailabilityService == null) {
            throw new IllegalStateException("Rishta request review service is not available");
        }
        RishtaRequest entity = rishtaRequestRepository.findByIdWithDetails(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Rishta request not found"));
        permissionService.assertCanReviewRishtaRequest(entity);
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        RishtaRequest saved = profileAvailabilityService.resumePausedRishtaRequest(
                entity,
                actor,
                request != null ? request.getNote() : null
        );
        return toPausedRishtaReviewResponse(saved);
    }

    @Transactional
    public RishtaRequestResponse cancelPausedRishtaRequest(UUID requestId, ResumePausedProposalRequest request) {
        if (rishtaRequestRepository == null || profileAvailabilityService == null) {
            throw new IllegalStateException("Rishta request review service is not available");
        }
        RishtaRequest entity = rishtaRequestRepository.findByIdWithDetails(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Rishta request not found"));
        permissionService.assertCanReviewRishtaRequest(entity);
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        RishtaRequest saved = profileAvailabilityService.cancelPausedRishtaRequest(
                entity,
                actor,
                request != null ? request.getNote() : null
        );
        return toPausedRishtaReviewResponse(saved);
    }

    // -------------------------------------------------------------------------
    // Task 7b: Bulk Assign / Reassign Owner + Leave Coverage
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public BulkAssignPipelinePreviewResponse previewBulkAssign(BulkAssignPipelineRequest request) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only ADMIN or SUPER_ADMIN can preview bulk assignment");
        }
        BulkAssignPipelineRequest safe = request != null ? request : new BulkAssignPipelineRequest();
        int effectiveCap = resolveBulkCap(safe.getLimit());

        if (!safe.isMatchFilter()) {
            List<UUID> ids = distinctNonNull(safe.getProposalIds());
            long total = ids.size();
            List<UUID> sampleIds = ids.stream().limit(10).toList();
            List<String> sampleBiz = sampleIds.isEmpty() ? List.of() :
                    proposalRepository.findAllById(sampleIds).stream().map(Proposal::getBusinessId).toList();
            return BulkAssignPipelinePreviewResponse.builder()
                    .totalMatching(total)
                    .maxBatchSize(MAX_BULK_BATCH_SIZE)
                    .willProcessCount((int) Math.min(total, effectiveCap))
                    .capped(total > effectiveCap)
                    .sampleProposalIds(sampleIds)
                    .sampleBusinessIds(sampleBiz)
                    .build();
        }

        RishtaLifecyclePhase phase = safe.getPhase() != null ? safe.getPhase().toLifecyclePhase() : RishtaLifecyclePhase.ACTIVE;
        RishtaPipelineQueryRepository.PipelineQueryFilter filter = buildPipelineFilter(
                safe.getSearch(), safe.getStage(), safe.getStatus(), safe.getCrmEmployeeId(),
                safe.getFromProfileId(), safe.getToProfileId(), safe.getDistrict(), safe.getSide(),
                safe.getPlanCode(), safe.getPaymentStatus(), safe.getSubscriptionStatus(),
                safe.getOverdueOnly(), safe.getUnassignedOnly(), safe.getNeedsReconciliationOnly(),
                safe.getSourceType(), safe.getFromDate(), safe.getToDate(), "lastActivityAt,desc",
                safe.getMilestoneFilter(), phase, safe.getPausedOnly()
        );
        if (filter == null || phase == RishtaLifecyclePhase.MATCHING) {
            return BulkAssignPipelinePreviewResponse.builder()
                    .totalMatching(0).maxBatchSize(MAX_BULK_BATCH_SIZE).willProcessCount(0).capped(false)
                    .sampleProposalIds(List.of()).sampleBusinessIds(List.of()).build();
        }

        long total = pipelineQueryRepository.countMatching(filter);
        List<UUID> sampleIds = pipelineQueryRepository.findMatchingIds(filter, 10);
        List<String> sampleBiz = sampleIds.isEmpty() ? List.of() :
                proposalRepository.findAllById(sampleIds).stream().map(Proposal::getBusinessId).toList();

        return BulkAssignPipelinePreviewResponse.builder()
                .totalMatching(total)
                .maxBatchSize(MAX_BULK_BATCH_SIZE)
                .willProcessCount((int) Math.min(total, effectiveCap))
                .capped(total > effectiveCap)
                .sampleProposalIds(sampleIds)
                .sampleBusinessIds(sampleBiz)
                .build();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BulkAssignPipelineResponse bulkAssign(BulkAssignPipelineRequest request) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only ADMIN or SUPER_ADMIN can perform bulk assignment");
        }
        if (request == null || request.getAssignedEmployeeId() == null) {
            throw new IllegalArgumentException("assignedEmployeeId is required for bulk assignment");
        }
        EmployeeAccount targetOwner = validateActiveAssignableEmployee(request.getAssignedEmployeeId());
        int effectiveCap = resolveBulkCap(request.getLimit());

        List<UUID> targetIds;
        boolean capped = false;
        if (!request.isMatchFilter()) {
            List<UUID> rawIds = distinctNonNull(request.getProposalIds());
            if (rawIds.isEmpty()) {
                throw new IllegalArgumentException("Select at least one proposal or set matchFilter=true");
            }
            if (rawIds.size() > MAX_BULK_BATCH_SIZE) {
                throw new IllegalArgumentException("Bulk assignment batch size cannot exceed " + MAX_BULK_BATCH_SIZE + " proposals.");
            }
            targetIds = rawIds;
        } else {
            RishtaLifecyclePhase phase = request.getPhase() != null ? request.getPhase().toLifecyclePhase() : RishtaLifecyclePhase.ACTIVE;
            RishtaPipelineQueryRepository.PipelineQueryFilter filter = buildPipelineFilter(
                    request.getSearch(), request.getStage(), request.getStatus(), request.getCrmEmployeeId(),
                    request.getFromProfileId(), request.getToProfileId(), request.getDistrict(), request.getSide(),
                    request.getPlanCode(), request.getPaymentStatus(), request.getSubscriptionStatus(),
                    request.getOverdueOnly(), request.getUnassignedOnly(), request.getNeedsReconciliationOnly(),
                    request.getSourceType(), request.getFromDate(), request.getToDate(), "lastActivityAt,desc",
                    request.getMilestoneFilter(), phase, request.getPausedOnly()
            );
            if (filter == null || phase == RishtaLifecyclePhase.MATCHING) {
                targetIds = List.of();
            } else {
                long totalMatching = pipelineQueryRepository.countMatching(filter);
                capped = totalMatching > effectiveCap;
                targetIds = pipelineQueryRepository.findMatchingIds(filter, effectiveCap);
            }
        }

        return executeBulkAssignList(targetIds, targetOwner, actor, request.getNote(), "MANUAL_BULK", effectiveCap, capped, true, null);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BulkAssignPipelineResponse reassignFromAgent(ReassignAgentProposalsRequest request) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only ADMIN or SUPER_ADMIN can reassign agent portfolios");
        }
        if (request == null || request.getFromEmployeeId() == null || request.getToEmployeeId() == null) {
            throw new IllegalArgumentException("Both fromEmployeeId and toEmployeeId are required");
        }
        if (request.getFromEmployeeId().equals(request.getToEmployeeId())) {
            throw new IllegalArgumentException("Source and target employees must be different");
        }
        employeeAccountRepository.findById(request.getFromEmployeeId())
                .orElseThrow(() -> new EntityNotFoundException("Source employee not found"));
        EmployeeAccount targetOwner = validateActiveAssignableEmployee(request.getToEmployeeId());
        int effectiveCap = resolveBulkCap(request.getLimit());

        long totalOpen = pipelineQueryRepository.countOpenOwnedByEmployee(request.getFromEmployeeId());
        boolean capped = totalOpen > effectiveCap;
        List<Proposal> openOwned = pipelineQueryRepository.findOpenOwnedByEmployee(request.getFromEmployeeId(), effectiveCap);

        if (request.isDryRun()) {
            List<BulkAssignPipelineResponse.ItemResult> previewItems = openOwned.stream()
                    .map(p -> BulkAssignPipelineResponse.ItemResult.builder()
                            .proposalId(p.getId())
                            .businessId(p.getBusinessId())
                            .success(true)
                            .message("Eligible for leave coverage reassignment to " + targetOwner.getFullName())
                            .assignedEmployeeId(targetOwner.getId())
                            .assignedEmployeeName(targetOwner.getFullName())
                            .build())
                    .toList();
            return BulkAssignPipelineResponse.builder()
                    .maxBatchSize(effectiveCap)
                    .requestedCount(previewItems.size())
                    .succeededCount(0)
                    .failedCount(0)
                    .capped(capped)
                    .targetEmployeeId(targetOwner.getId())
                    .targetEmployeeName(targetOwner.getFullName())
                    .reasonCode("MANUAL_BULK")
                    .results(previewItems)
                    .build();
        }

        List<UUID> targetIds = openOwned.stream().map(Proposal::getId).toList();
        String note = !isBlank(request.getReason()) ? request.getReason().trim() : "Leave coverage agent portfolio reassignment";
        return executeBulkAssignList(targetIds, targetOwner, actor, note, "MANUAL_BULK", effectiveCap, capped, false, request.getFromEmployeeId());
    }

    private BulkAssignPipelineResponse executeBulkAssignList(
            List<UUID> proposalIds,
            EmployeeAccount targetOwner,
            EmployeeAccount actor,
            String note,
            String reasonCode,
            int maxBatchSize,
            boolean capped,
            boolean requireUnassigned,
            UUID expectedPreviousOwnerId
    ) {
        if (bulkAssignItemExecutor == null) {
            throw new IllegalStateException("RishtaPipelineBulkAssignItemExecutor is required for bulk assignment");
        }
        Map<UUID, String> bizById = proposalIds.isEmpty() ? Map.of() :
                proposalRepository.findAllById(proposalIds).stream()
                        .collect(Collectors.toMap(Proposal::getId, p -> p.getBusinessId() != null ? p.getBusinessId() : "", (a, b) -> a));

        List<BulkAssignPipelineResponse.ItemResult> results = new ArrayList<>(proposalIds.size());
        int succeeded = 0;
        int failed = 0;
        for (UUID proposalId : proposalIds) {
            try {
                BulkAssignPipelineResponse.ItemResult itemResult = bulkAssignItemExecutor.assignSingleProposal(
                        proposalId,
                        targetOwner.getId(),
                        actor.getId(),
                        note,
                        reasonCode,
                        requireUnassigned,
                        expectedPreviousOwnerId
                );
                results.add(itemResult);
                succeeded++;
            } catch (Exception ex) {
                results.add(bulkAssignItemExecutor.mapFailure(proposalId, bizById.get(proposalId), ex));
                failed++;
            }
        }

        return BulkAssignPipelineResponse.builder()
                .maxBatchSize(maxBatchSize)
                .requestedCount(proposalIds.size())
                .succeededCount(succeeded)
                .failedCount(failed)
                .capped(capped)
                .targetEmployeeId(targetOwner.getId())
                .targetEmployeeName(targetOwner.getFullName())
                .reasonCode(reasonCode)
                .results(results)
                .build();
    }

    private int resolveBulkCap(Integer limit) {
        if (limit == null || limit <= 0) {
            return MAX_BULK_BATCH_SIZE;
        }
        return Math.min(limit, MAX_BULK_BATCH_SIZE);
    }

    private List<UUID> distinctNonNull(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private EmployeeAccount validateActiveAssignableEmployee(UUID targetId) {
        EmployeeAccount targetOwner = employeeAccountRepository.findById(targetId)
                .orElseThrow(() -> new EntityNotFoundException("Target employee not found"));
        if (targetOwner.getDeletedAt() != null || targetOwner.getStatus() != EmployeeStatus.ACTIVE) {
            throw new IllegalArgumentException("Target owner must be an active employee");
        }
        if (targetOwner.getRole() != EmployeeRole.CRM_AGENT
                && targetOwner.getRole() != EmployeeRole.ADMIN
                && targetOwner.getRole() != EmployeeRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("Target owner must have CRM_AGENT, ADMIN, or SUPER_ADMIN role");
        }
        return targetOwner;
    }

    // -------------------------------------------------------------------------
    // Task 7c: Streaming CSV Export with PII minimization + Formula Injection Protection
    // -------------------------------------------------------------------------

    public enum CsvExportColumnMode {
        OPS_MINIMAL,
        ADMIN_STANDARD,
        SUPER_ADMIN_WITH_PARENTS
    }

    public record CsvExportPlan(
            EmployeeAccount actor,
            RishtaPipelineQueryRepository.PipelineQueryFilter filter,
            long totalMatching,
            boolean truncated,
            String filterSummary,
            CsvExportColumnMode columnMode,
            boolean includeParentNames,
            String sensitiveExportReason
    ) {}

    @Transactional(readOnly = true)
    public CsvExportPlan prepareCsvExport(
            String search,
            RishtaPipelineStage stage,
            ProposalStatus status,
            UUID crmEmployeeId,
            UUID fromProfileId,
            UUID toProfileId,
            String district,
            String side,
            String planCode,
            String paymentStatus,
            String subscriptionStatus,
            Boolean overdueOnly,
            Boolean unassignedOnly,
            Boolean needsReconciliationOnly,
            ProposalSourceType sourceType,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            MilestonePipelineFilter milestoneFilter,
            RishtaLifecyclePhase phase,
            Boolean pausedOnly,
            boolean includeParentNames,
            String sensitiveExportReason
    ) {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isPortfolioWideViewer(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only ADMIN, SUPER_ADMIN, and OPS_MANAGER can export pipeline CSV");
        }
        String normalizedSensitiveReason = null;
        if (includeParentNames) {
            if (!permissionService.isSuperAdmin(actor)) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Only SUPER_ADMIN may include parent names in CSV export"
                );
            }
            if (com.shadiwaley.server.common.validation.TextEvidenceValidator.isMissingOrTrivial(
                    sensitiveExportReason,
                    com.shadiwaley.server.common.validation.TextEvidenceValidator.DEFAULT_MIN_LENGTH
            )) {
                throw new IllegalStateException(
                        "Exporting parent names requires a meaningful documented reason (at least 4 non-trivial characters)."
                );
            }
            normalizedSensitiveReason = sensitiveExportReason.trim();
        }
        CsvExportColumnMode columnMode = !permissionService.isAdmin(actor)
                ? CsvExportColumnMode.OPS_MINIMAL
                : (includeParentNames ? CsvExportColumnMode.SUPER_ADMIN_WITH_PARENTS : CsvExportColumnMode.ADMIN_STANDARD);
        if (phase == RishtaLifecyclePhase.MATCHING) {
            return new CsvExportPlan(actor, null, 0L, false, "phase=MATCHING", columnMode, includeParentNames, normalizedSensitiveReason);
        }
        RishtaPipelineQueryRepository.PipelineQueryFilter filter = buildPipelineFilter(
                search, stage, status, crmEmployeeId, fromProfileId, toProfileId,
                district, side, planCode, paymentStatus, subscriptionStatus,
                overdueOnly, unassignedOnly, needsReconciliationOnly,
                sourceType, fromDate, toDate, sort, milestoneFilter, phase, pausedOnly
        );
        long total = filter != null ? pipelineQueryRepository.countMatching(filter) : 0L;
        String filterSummary = String.format(
                "phase=%s,stage=%s,status=%s,pausedOnly=%s,overdueOnly=%s,unassignedOnly=%s,needsReconciliationOnly=%s,district=%s",
                phase != null ? phase.name() : "ALL",
                stage != null ? stage.name() : "",
                status != null ? status.name() : "",
                pausedOnly,
                overdueOnly,
                unassignedOnly,
                needsReconciliationOnly,
                isBlank(district) ? "" : district.trim()
        );
        return new CsvExportPlan(actor, filter, total, total > MAX_CSV_EXPORT_ROWS, filterSummary, columnMode, includeParentNames, normalizedSensitiveReason);
    }

    @Transactional(readOnly = true)
    public int writeCsvRows(CsvExportPlan plan, OutputStream outputStream) throws IOException {
        CsvExportColumnMode columnMode = plan.columnMode() != null ? plan.columnMode() : CsvExportColumnMode.OPS_MINIMAL;
        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        writer.write('\uFEFF'); // UTF-8 BOM for Excel readability
        writer.write(csvHeader(columnMode));
        writer.newLine();

        int exported = 0;
        if (plan.filter() != null) {
            int chunkSize = 200;
            int pageIdx = 0;
            while (exported < MAX_CSV_EXPORT_ROWS) {
                int toFetch = Math.min(chunkSize, MAX_CSV_EXPORT_ROWS - exported);
                Page<Proposal> chunk = pipelineQueryRepository.search(plan.filter(), PageRequest.of(pageIdx, toFetch));
                if (chunk.isEmpty()) {
                    break;
                }
                List<RishtaPipelineItemResponse> rows = mapProposalsBatch(chunk.getContent());
                for (RishtaPipelineItemResponse row : rows) {
                    if (exported >= MAX_CSV_EXPORT_ROWS) {
                        break;
                    }
                    writer.write(formatCsvRow(row, columnMode));
                    writer.newLine();
                    exported++;
                }
                if (chunk.isLast()) {
                    break;
                }
                pageIdx++;
            }
        }
        writer.flush();
        return exported;
    }

    @Transactional
    public void recordCsvExportAudit(
            EmployeeAccount actor,
            String filterSummary,
            int exportedRows,
            boolean truncated,
            boolean includeParentNames,
            String sensitiveExportReason
    ) {
        auditLogService.record(
                AuditAction.PIPELINE_CSV_EXPORTED,
                AuditEntityType.PROPOSAL,
                actor != null ? actor.getId() : null,
                "Exported " + exportedRows + " pipeline rows to CSV" + (includeParentNames ? " (including parent names)" : ""),
                String.format(
                        "{\"actor\":\"%s\",\"actorId\":\"%s\",\"role\":\"%s\",\"rowCount\":%d,\"truncated\":%s,\"maxRows\":%d,\"includeParentNames\":%s,\"sensitiveExportReason\":\"%s\",\"filters\":\"%s\"}",
                        csvEscapeJson(actor != null ? actor.getFullName() : "System"),
                        actor != null ? actor.getId() : null,
                        actor != null && actor.getRole() != null ? actor.getRole().name() : "",
                        exportedRows,
                        truncated,
                        MAX_CSV_EXPORT_ROWS,
                        includeParentNames,
                        csvEscapeJson(sensitiveExportReason),
                        csvEscapeJson(filterSummary)
                )
        );
    }

    public static String csvHeader(CsvExportColumnMode mode) {
        return switch (mode) {
            case OPS_MINIMAL -> String.join(",",
                    "Proposal ID", "Lifecycle Phase", "Paused", "Status", "Pipeline Stage",
                    "Overall Milestone", "Engagement State", "Nikah State",
                    "From Profile ID", "From District",
                    "To Profile ID", "To District",
                    "CRM Case ID", "Assigned CRM Agent", "Channel / Source", "Plan", "Payment Status",
                    "Subscription Status", "Overdue", "Needs Reconciliation", "Sent At", "Last Activity At", "Outcome ID");
            case ADMIN_STANDARD -> String.join(",",
                    "Proposal ID", "Lifecycle Phase", "Paused", "Status", "Pipeline Stage",
                    "Overall Milestone", "Engagement State", "Nikah State",
                    "From Profile ID", "From Candidate", "From Phone (Masked)", "From District",
                    "To Profile ID", "To Candidate", "To Phone (Masked)", "To District",
                    "CRM Case ID", "Assigned CRM Agent", "Channel / Source", "Plan", "Payment Status",
                    "Subscription Status", "Overdue", "Needs Reconciliation", "Sent At", "Last Activity At", "Outcome ID");
            case SUPER_ADMIN_WITH_PARENTS -> String.join(",",
                    "Proposal ID", "Lifecycle Phase", "Paused", "Status", "Pipeline Stage",
                    "Overall Milestone", "Engagement State", "Nikah State",
                    "From Profile ID", "From Candidate", "From Parent", "From Phone (Masked)", "From District",
                    "To Profile ID", "To Candidate", "To Parent", "To Phone (Masked)", "To District",
                    "CRM Case ID", "Assigned CRM Agent", "Channel / Source", "Plan", "Payment Status",
                    "Subscription Status", "Overdue", "Needs Reconciliation", "Sent At", "Last Activity At", "Outcome ID");
        };
    }

    public static String formatCsvRow(RishtaPipelineItemResponse row, CsvExportColumnMode mode) {
        String proposalIdCell = csvCell(row.getProposalBusinessId() != null ? row.getProposalBusinessId() : (row.getProposalId() != null ? row.getProposalId().toString() : ""));
        String phaseCell = csvCell(row.getLifecyclePhaseLabel() != null ? row.getLifecyclePhaseLabel() : (row.getLifecyclePhase() != null ? row.getLifecyclePhase().name() : ""));
        String pausedCell = csvCell(Boolean.toString(row.isPaused()));
        String statusCell = csvCell(row.getStatus() != null ? row.getStatus().name() : "");
        String stageCell = csvCell(row.getPipelineStageLabel());
        String milestoneCell = csvCell(row.getOverallStageLabel());
        String engagementCell = csvCell(row.getEngagementState());
        String nikahCell = csvCell(row.getNikahState());
        String fromProfileCell = csvCell(row.getFromProfileBusinessId());
        String fromDistrictCell = csvCell(row.getFromDistrict());
        String toProfileCell = csvCell(row.getToProfileBusinessId());
        String toDistrictCell = csvCell(row.getToDistrict());
        String caseCell = csvCell(row.getCrmCaseBusinessId());
        String agentCell = csvCell(row.getAssignedEmployeeName());
        String sourceCell = csvCell(row.getSourceType() != null ? row.getSourceType().name() : "");
        String planCell = csvCell(row.getFromPlanName());
        String paymentCell = csvCell(row.getFromPaymentStatus());
        String subCell = csvCell(row.getFromSubscriptionStatus());
        String overdueCell = csvCell(Boolean.toString(row.isOverdue()));
        String reconCell = csvCell(Boolean.toString(row.isNeedsReconciliation()));
        String sentCell = csvCell(row.getSentAt() != null ? row.getSentAt().toString() : "");
        String activityCell = csvCell(row.getLastActivityAt() != null ? row.getLastActivityAt().toString() : "");
        String outcomeCell = csvCell(row.getOutcomeBusinessId());

        return switch (mode) {
            case OPS_MINIMAL -> String.join(",",
                    proposalIdCell, phaseCell, pausedCell, statusCell, stageCell,
                    milestoneCell, engagementCell, nikahCell,
                    fromProfileCell, fromDistrictCell,
                    toProfileCell, toDistrictCell,
                    caseCell, agentCell, sourceCell, planCell, paymentCell,
                    subCell, overdueCell, reconCell, sentCell, activityCell, outcomeCell);
            case ADMIN_STANDARD -> String.join(",",
                    proposalIdCell, phaseCell, pausedCell, statusCell, stageCell,
                    milestoneCell, engagementCell, nikahCell,
                    fromProfileCell, csvCell(row.getFromCandidateName()), csvCell(maskPhone(row.getFromPhone())), fromDistrictCell,
                    toProfileCell, csvCell(row.getToCandidateName()), csvCell(maskPhone(row.getToPhone())), toDistrictCell,
                    caseCell, agentCell, sourceCell, planCell, paymentCell,
                    subCell, overdueCell, reconCell, sentCell, activityCell, outcomeCell);
            case SUPER_ADMIN_WITH_PARENTS -> String.join(",",
                    proposalIdCell, phaseCell, pausedCell, statusCell, stageCell,
                    milestoneCell, engagementCell, nikahCell,
                    fromProfileCell, csvCell(row.getFromCandidateName()), csvCell(row.getFromParentName()), csvCell(maskPhone(row.getFromPhone())), fromDistrictCell,
                    toProfileCell, csvCell(row.getToCandidateName()), csvCell(row.getToParentName()), csvCell(maskPhone(row.getToPhone())), toDistrictCell,
                    caseCell, agentCell, sourceCell, planCell, paymentCell,
                    subCell, overdueCell, reconCell, sentCell, activityCell, outcomeCell);
        };
    }

    public static String csvCell(String raw) {
        if (raw == null) {
            return "\"\"";
        }
        String sanitized = raw.replace("\r\n", " ").replace('\n', ' ');
        String trimmedStart = sanitized.stripLeading();
        boolean needsFormulaGuard = !sanitized.isEmpty() && (
                sanitized.charAt(0) == '=' || sanitized.charAt(0) == '+' || sanitized.charAt(0) == '-'
                        || sanitized.charAt(0) == '@' || sanitized.charAt(0) == '\t' || sanitized.charAt(0) == '\r'
                        || (!trimmedStart.isEmpty() && (trimmedStart.charAt(0) == '=' || trimmedStart.charAt(0) == '+'
                        || trimmedStart.charAt(0) == '-' || trimmedStart.charAt(0) == '@'))
        );
        if (needsFormulaGuard) {
            sanitized = "'" + sanitized;
        }
        return "\"" + sanitized.replace("\"", "\"\"") + "\"";
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return "";
        }
        String digits = phone.trim();
        if (digits.length() <= 4) {
            return "****";
        }
        return "******" + digits.substring(digits.length() - 4);
    }

    private String csvEscapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // -------------------------------------------------------------------------
    // Task 7d: Combined Legacy Reconciliation & Duplicate ACCEPTED Overview
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public ConfirmationLockBackfillResponse getFixedRishtasWithoutLockReport() {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(actor) && !permissionService.isOpsManager(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only ADMIN, SUPER_ADMIN, or OPS_MANAGER can view fixed rishtas without lock");
        }
        return profileAvailabilityService != null
                ? profileAvailabilityService.getFixedRishtasWithoutLockReport(actor)
                : ConfirmationLockBackfillResponse.builder()
                        .dryRun(true)
                        .conflicts(List.of())
                        .unlockedConfirmedProposals(List.of())
                        .build();
    }

    @Transactional(readOnly = true)
    public RishtaReconciliationOverviewResponse getReconciliationOverview() {
        EmployeeAccount actor = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Only ADMIN or SUPER_ADMIN can view legacy reconciliation overview");
        }
        RishtaReconciliationReportResponse report = rishtaReconciliationService != null
                ? rishtaReconciliationService.generateDryRunReport()
                : RishtaReconciliationReportResponse.builder().readOnlyDryRun(true).issues(List.of()).issuesByCategory(Map.of()).build();
        ConfirmationLockBackfillResponse lockDryRun = null;
        if (profileAvailabilityService != null) {
            ConfirmationLockBackfillRequest dryReq = new ConfirmationLockBackfillRequest();
            dryReq.setDryRun(true);
            dryReq.setPauseConflictingActives(false);
            lockDryRun = profileAvailabilityService.backfillConfirmationLocks(dryReq, actor);
        }
        long flaggedCount = rishtaReconciliationService != null
                ? rishtaReconciliationService.findProposalReconciliationIssuesMap().size()
                : 0L;

        return RishtaReconciliationOverviewResponse.builder()
                .reconciliationReport(report)
                .confirmationLockDryRun(lockDryRun)
                .flaggedProposalCount(flaggedCount)
                .build();
    }

    private RishtaRequestResponse toPausedRishtaReviewResponse(RishtaRequest request) {
        return RishtaRequestResponse.builder()
                .requestId(request.getId())
                .profileId(request.getReceiverProfile() != null ? request.getReceiverProfile().getId() : null)
                .displayId(request.getBusinessId())
                .candidateFirstName(request.getReceiverProfile() != null ? request.getReceiverProfile().getCandidateFirstName() : null)
                .status(request.getStatus())
                .paused(request.isPaused())
                .holdNotice(request.isPaused() ? "This request is currently on hold." : null)
                .senderNote(request.getSenderNote())
                .chatEnabled(request.isChatEnabled() && !request.isPaused())
                .createdAt(request.getCreatedAt())
                .build();
    }

}
