package com.shadiwaley.server.crm.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.crm.domain.CrmCasePriority;
import com.shadiwaley.server.crm.domain.CrmCaseStage;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.domain.CrmCaseType;
import com.shadiwaley.server.crm.domain.CrmTimelineEventType;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCaseTimeline;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseTimelineRepository;
import com.shadiwaley.server.employee.domain.EmployeeAccountStatus;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.domain.EmployeeStatus;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.employee.infrastructure.repository.EmployeeAccountRepository;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishtapipeline.dto.response.LegacyCaseBackfillResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Ensures proposals have a primary CRM case and resolves configurable, concurrency-safe owner
 * routing across active CRM agents by district, mother tongue, and live active-case workload.
 */
@Service
@RequiredArgsConstructor
public class CrmCaseHandoffService {

    /**
     * Canonical supported language codes matching {@code UserProfile.motherTongue} in
     * {@code OnboardingOptionsService}: URDU, HINDI, ENGLISH, ARABIC, BENGALI, PUNJABI,
     * GUJARATI, MARATHI, TAMIL, TELUGU, OTHER.
     */
    public static final List<String> SUPPORTED_LANGUAGES = List.of(
            "URDU",
            "HINDI",
            "ENGLISH",
            "ARABIC",
            "BENGALI",
            "PUNJABI",
            "GUJARATI",
            "MARATHI",
            "TAMIL",
            "TELUGU",
            "OTHER"
    );

    private static final List<CrmCaseStatus> ACTIVE_CASE_STATUSES = List.of(
            CrmCaseStatus.OPEN,
            CrmCaseStatus.IN_PROGRESS,
            CrmCaseStatus.WAITING_FOR_FAMILY,
            CrmCaseStatus.WAITING_FOR_INTERNAL_REVIEW
    );

    private final CrmAutoAssignmentProperties autoAssignProperties;
    private final EmployeeAccountRepository employeeAccountRepository;
    private final CrmCaseRepository crmCaseRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final CrmCaseTimelineRepository crmCaseTimelineRepository;
    private final AuditLogService auditLogService;
    private ProposalRepository proposalRepository;
    private jakarta.persistence.EntityManager entityManager;

    public enum OwnerAssignmentMode {
        ALLOW_ANY,
        REQUIRE_UNASSIGNED,
        REQUIRE_EXPECTED_OWNER
    }

    @Autowired(required = false)
    public void setProposalRepository(ProposalRepository proposalRepository) {
        this.proposalRepository = proposalRepository;
    }

    @Autowired(required = false)
    public void setEntityManager(jakarta.persistence.EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Normalizes a comma/semicolon-separated language list (trimmed, uppercased, deduplicated)
     * so employee {@code assignedLanguages} compares cleanly with {@code UserProfile.motherTongue}.
     */
    public static String normalizeLanguagesCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Set<String> tokens = parseLanguageTokens(raw);
        if (tokens.isEmpty()) {
            return null;
        }
        String joined = String.join(", ", tokens);
        return joined.length() > 255 ? joined.substring(0, 255) : joined;
    }

    public static Set<String> parseLanguageTokens(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String part : raw.split("[,;/]+")) {
            String token = normalizeLanguageToken(part);
            if (token != null) {
                normalized.add(token);
            }
        }
        return normalized;
    }

    public static String normalizeLanguageToken(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Selects and atomically reserves the highest-scoring active CRM agent based on district,
     * mother tongue, and live active load while enforcing {@code maxActiveCasesPerAgent} under concurrency.
     */
    @Transactional
    public EmployeeAccount findBestAvailableAgent(UserProfile fromProfile, UserProfile toProfile) {
        if (!autoAssignProperties.isEnabled()) {
            return null;
        }

        List<EmployeeAccount> activeAgents = employeeAccountRepository
                .findByRoleAndStatusAndAccountStatusAndDeletedAtIsNullOrderByFullNameAsc(
                        EmployeeRole.CRM_AGENT,
                        EmployeeStatus.ACTIVE,
                        EmployeeAccountStatus.ACTIVE
                );
        if (activeAgents.isEmpty()) {
            return null;
        }

        Set<String> targetDistricts = collectDistricts(fromProfile, toProfile);
        Set<String> targetLanguages = collectLanguages(fromProfile, toProfile);
        Map<UUID, Long> snapshotLoad = loadActiveCaseCounts();

        record ScoredCandidate(EmployeeAccount agent, int score, long load) {}
        List<ScoredCandidate> ranked = new ArrayList<>();

        for (EmployeeAccount agent : activeAgents) {
            long currentLoad = snapshotLoad.getOrDefault(agent.getId(), 0L);
            if (currentLoad >= autoAssignProperties.getMaxActiveCasesPerAgent()) {
                continue;
            }

            int score = 0;
            if (matchesDistrict(agent.getAssignedDistrict(), targetDistricts)) {
                score += autoAssignProperties.getDistrictWeight();
            }
            if (matchesLanguage(agent.getAssignedLanguages(), targetLanguages)) {
                score += autoAssignProperties.getLanguageWeight();
            }

            if (autoAssignProperties.isRequireRegionOrLanguageMatch() && score == 0) {
                continue;
            }

            ranked.add(new ScoredCandidate(agent, score, currentLoad));
        }

        ranked.sort(Comparator
                .comparingInt(ScoredCandidate::score).reversed()
                .thenComparingLong(ScoredCandidate::load)
                .thenComparing(c -> c.agent().getFullName(), Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparing(c -> c.agent().getId()));

        for (ScoredCandidate candidate : ranked) {
            EmployeeAccount locked = employeeAccountRepository
                    .findByIdForUpdate(candidate.agent().getId())
                    .orElse(candidate.agent());
            if (locked.getDeletedAt() != null
                    || locked.getStatus() != EmployeeStatus.ACTIVE
                    || locked.getAccountStatus() != EmployeeAccountStatus.ACTIVE) {
                continue;
            }
            long liveLoad = crmCaseRepository.countByAssignedEmployeeIdAndStatusIn(
                    locked.getId(),
                    ACTIVE_CASE_STATUSES
            );
            if (liveLoad < autoAssignProperties.getMaxActiveCasesPerAgent()) {
                return locked;
            }
        }

        return null;
    }

    /**
     * Ensures the supplied proposal is linked to a primary CRM case.
     * Reuses an existing active case for either participant or creates a primary case if absent.
     */
    @Transactional
    public CrmCase ensurePrimaryCaseForProposal(
            Proposal proposal,
            EmployeeAccount preferredOwner,
            EmployeeAccount actorEmployee,
            boolean allowAutoAssign,
            String source,
            String summaryNote
    ) {
        if (proposal == null) {
            throw new IllegalArgumentException("Proposal must not be null");
        }

        if (proposal.getCrmCase() != null) {
            CrmCase existing = proposal.getCrmCase();
            if (existing.getAssignedEmployee() == null) {
                boolean isAuto = preferredOwner == null && allowAutoAssign;
                EmployeeAccount owner = preferredOwner != null
                        ? preferredOwner
                        : (allowAutoAssign ? findBestAvailableAgent(proposal.getFromProfile(), proposal.getToProfile()) : null);
                if (owner != null) {
                    existing.setAssignedEmployee(owner);
                    if (existing.getStatus() == CrmCaseStatus.OPEN) {
                        existing.setStatus(CrmCaseStatus.IN_PROGRESS);
                    }
                    existing = crmCaseRepository.saveAndFlush(existing);
                    recordOwnerAssignmentHistory(
                            existing,
                            proposal,
                            null,
                            owner,
                            actorEmployee,
                            isAuto ? "AUTO_ASSIGN" : "ASSIGN",
                            isAuto ? "AUTO" : "MANUAL",
                            isAuto ? "Auto-assigned existing CRM case during proposal handoff" : "Assigned primary owner on proposal handoff"
                    );
                }
            }
            return existing;
        }

        UserProfile fromProfile = proposal.getFromProfile();
        UserProfile toProfile = proposal.getToProfile();
        CrmCase existingActive = findBestExistingActiveCase(fromProfile, toProfile);

        if (existingActive != null) {
            if (existingActive.getId() != null) {
                existingActive = crmCaseRepository.lockForFollowUpCreation(existingActive.getId()).orElse(existingActive);
            }
            if (existingActive.getAssignedEmployee() == null) {
                boolean isAuto = preferredOwner == null && allowAutoAssign;
                EmployeeAccount owner = preferredOwner != null
                        ? preferredOwner
                        : (allowAutoAssign ? findBestAvailableAgent(fromProfile, toProfile) : null);
                if (owner != null) {
                    if (existingActive.getId() != null) {
                        int claimed = crmCaseRepository.claimUnassignedCaseAtomically(
                                existingActive.getId(), owner, Instant.now()
                        );
                        if (claimed > 0) {
                            refreshManagedCase(existingActive, owner);
                            recordOwnerAssignmentHistory(
                                    existingActive,
                                    proposal,
                                    null,
                                    owner,
                                    actorEmployee,
                                    isAuto ? "AUTO_ASSIGN" : "ASSIGN",
                                    isAuto ? "AUTO" : "MANUAL",
                                    isAuto ? "Auto-assigned existing CRM case during proposal handoff" : "Assigned primary owner during proposal handoff"
                            );
                        } else if (entityManager != null && entityManager.contains(existingActive)) {
                            entityManager.refresh(existingActive);
                        }
                    } else {
                        existingActive.setAssignedEmployee(owner);
                        if (existingActive.getStatus() == CrmCaseStatus.OPEN) {
                            existingActive.setStatus(CrmCaseStatus.IN_PROGRESS);
                        }
                        existingActive = crmCaseRepository.saveAndFlush(existingActive);
                        recordOwnerAssignmentHistory(
                                existingActive,
                                proposal,
                                null,
                                owner,
                                actorEmployee,
                                isAuto ? "AUTO_ASSIGN" : "ASSIGN",
                                isAuto ? "AUTO" : "MANUAL",
                                isAuto ? "Auto-assigned existing CRM case during proposal handoff" : "Assigned primary owner during proposal handoff"
                        );
                    }
                }
            }
            proposal.setCrmCase(existingActive);
            return existingActive;
        }

        UserProfile anchorProfile = fromProfile != null ? fromProfile : toProfile;
        if (anchorProfile == null || anchorProfile.getUserAccount() == null) {
            throw new IllegalStateException("Proposal lacks a valid participant profile for CRM case creation");
        }

        boolean isAuto = preferredOwner == null && allowAutoAssign;
        EmployeeAccount resolvedOwner = preferredOwner != null
                ? preferredOwner
                : (allowAutoAssign ? findBestAvailableAgent(fromProfile, toProfile) : null);

        CrmCase primaryCase = new CrmCase();
        primaryCase.setUserAccount(anchorProfile.getUserAccount());
        primaryCase.setUserProfile(anchorProfile);
        primaryCase.setAssignedEmployee(resolvedOwner);
        primaryCase.setCaseType(CrmCaseType.RISHTA_FOLLOW_UP);
        primaryCase.setPriority(CrmCasePriority.MEDIUM);
        primaryCase.setStatus(resolvedOwner != null ? CrmCaseStatus.IN_PROGRESS : CrmCaseStatus.OPEN);
        primaryCase.setStage(resolveStageForProposal(proposal.getStatus()));
        primaryCase.setSource(source != null && !source.isBlank() ? source : "PROPOSAL_HANDOFF");
        primaryCase.setSummary(buildCaseSummary(proposal, summaryNote));
        primaryCase.setCreatedByEmployee(actorEmployee);

        CrmCase saved = crmCaseRepository.saveAndFlush(primaryCase);
        proposal.setCrmCase(saved);

        saveTimeline(
                saved,
                CrmTimelineEventType.CASE_CREATED,
                "Primary CRM case created",
                buildCaseCreatedDescription(proposal, resolvedOwner),
                actorEmployee != null ? actorEmployee.getFullName() : "System",
                null,
                saved.getStatus().name()
        );

        auditLogService.record(
                AuditAction.CRM_CASE_CREATED,
                AuditEntityType.CRM_CASE,
                saved.getId(),
                "Primary CRM case auto-linked to proposal " + (proposal.getBusinessId() != null ? proposal.getBusinessId() : proposal.getId()),
                buildAssignmentMetadataJson(
                        actorEmployee,
                        null,
                        resolvedOwner,
                        resolvedOwner != null ? (isAuto ? "AUTO_ASSIGN" : "ASSIGN") : "CASE_CREATED",
                        isAuto ? "AUTO" : "MANUAL",
                        proposal,
                        saved,
                        summaryNote
                )
        );

        if (resolvedOwner != null) {
            recordOwnerAssignmentHistory(
                    saved,
                    proposal,
                    null,
                    resolvedOwner,
                    actorEmployee,
                    isAuto ? "AUTO_ASSIGN" : "ASSIGN",
                    isAuto ? "AUTO" : "MANUAL",
                    isAuto ? "Auto-assigned on primary CRM case creation" : "Assigned on primary CRM case creation"
            );
        }

        return saved;
    }

    /**
     * Atomically claims or assigns/reassigns an explicit owner to a proposal.
     * Prevents race conditions via pessimistic row lock on proposal + CRM case and atomic conditional claim.
     */
    @Transactional
    public CrmCase assignProposalOwner(
            Proposal proposal,
            EmployeeAccount targetOwner,
            EmployeeAccount actor,
            String note,
            boolean claimOnly
    ) {
        return assignProposalOwner(proposal, targetOwner, actor, note, claimOnly, "MANUAL", false);
    }

    /**
     * Atomically claims/assigns/reassigns owner with configurable audit reason (e.g., MANUAL or MANUAL_BULK)
     * and optional capacity enforcement against {@code maxActiveCasesPerAgent}.
     */
    @Transactional
    public CrmCase assignProposalOwner(
            Proposal proposal,
            EmployeeAccount targetOwner,
            EmployeeAccount actor,
            String note,
            boolean claimOnly,
            String reasonCode,
            boolean enforceCapacityLimit
    ) {
        return assignProposalOwnerWithPrecondition(
                proposal,
                targetOwner,
                actor,
                note,
                claimOnly ? OwnerAssignmentMode.REQUIRE_UNASSIGNED : OwnerAssignmentMode.ALLOW_ANY,
                claimOnly ? "PROPOSAL_ALREADY_CLAIMED" : null,
                null,
                reasonCode,
                enforceCapacityLimit
        );
    }

    /**
     * Concurrency-safe conditional assignment for bulk assign ("assign unassigned" -> {@code ALREADY_ASSIGNED})
     * and agent leave coverage ("reassign from agent X" -> {@code OWNER_MISMATCH}).
     */
    @Transactional
    public CrmCase assignProposalOwnerForBulk(
            Proposal proposal,
            EmployeeAccount targetOwner,
            EmployeeAccount actor,
            String note,
            boolean requireUnassigned,
            UUID expectedPreviousOwnerId,
            String reasonCode,
            boolean enforceCapacityLimit
    ) {
        if (requireUnassigned) {
            return assignProposalOwnerWithPrecondition(
                    proposal,
                    targetOwner,
                    actor,
                    note,
                    OwnerAssignmentMode.REQUIRE_UNASSIGNED,
                    "ALREADY_ASSIGNED",
                    null,
                    reasonCode,
                    enforceCapacityLimit
            );
        }
        if (expectedPreviousOwnerId == null) {
            throw new IllegalArgumentException("Expected previous owner is required when reassigning owned proposals");
        }
        return assignProposalOwnerWithPrecondition(
                proposal,
                targetOwner,
                actor,
                note,
                OwnerAssignmentMode.REQUIRE_EXPECTED_OWNER,
                "OWNER_MISMATCH",
                expectedPreviousOwnerId,
                reasonCode,
                enforceCapacityLimit
        );
    }

    private CrmCase assignProposalOwnerWithPrecondition(
            Proposal proposal,
            EmployeeAccount targetOwner,
            EmployeeAccount actor,
            String note,
            OwnerAssignmentMode mode,
            String conflictCode,
            UUID expectedPreviousOwnerId,
            String reasonCode,
            boolean enforceCapacityLimit
    ) {
        if (targetOwner == null) {
            throw new IllegalArgumentException("Target owner must not be null");
        }
        String resolvedReason = (reasonCode != null && !reasonCode.isBlank()) ? reasonCode.trim() : "MANUAL";
        String resolvedConflictCode = (conflictCode != null && !conflictCode.isBlank())
                ? conflictCode
                : "PROPOSAL_ALREADY_CLAIMED";

        EmployeeAccount effectiveTarget = targetOwner;
        if (enforceCapacityLimit && targetOwner.getId() != null) {
            effectiveTarget = employeeAccountRepository.findByIdForUpdate(targetOwner.getId()).orElse(targetOwner);
        }

        CrmCase existingCase = proposal.getCrmCase();
        if (existingCase != null && existingCase.getId() != null) {
            existingCase = crmCaseRepository.lockForFollowUpCreation(existingCase.getId()).orElse(existingCase);
            proposal.setCrmCase(existingCase);
        }

        EmployeeAccount previousOwner = existingCase != null ? existingCase.getAssignedEmployee() : null;
        if (mode == OwnerAssignmentMode.REQUIRE_UNASSIGNED) {
            if (previousOwner != null) {
                boolean strictUnassigned = "ALREADY_ASSIGNED".equals(resolvedConflictCode);
                if (strictUnassigned || !previousOwner.getId().equals(effectiveTarget.getId())) {
                    throw new LifecycleConflictException(
                            resolvedConflictCode,
                            "Proposal is already assigned to " + previousOwner.getFullName()
                    );
                }
                return existingCase;
            }
        } else if (mode == OwnerAssignmentMode.REQUIRE_EXPECTED_OWNER) {
            if (existingCase == null || previousOwner == null || !previousOwner.getId().equals(expectedPreviousOwnerId)) {
                throw new LifecycleConflictException(
                        resolvedConflictCode,
                        "Proposal is no longer assigned to the expected source employee"
                );
            }
        }

        boolean needsCapacityCheck = enforceCapacityLimit && (
                existingCase == null
                        || previousOwner == null
                        || !previousOwner.getId().equals(effectiveTarget.getId())
        );
        if (needsCapacityCheck) {
            long liveLoad = crmCaseRepository.countByAssignedEmployeeIdAndStatusIn(
                    effectiveTarget.getId(),
                    ACTIVE_CASE_STATUSES
            );
            if (liveLoad >= autoAssignProperties.getMaxActiveCasesPerAgent()) {
                throw new LifecycleConflictException(
                        "AGENT_CAPACITY_REACHED",
                        "Agent " + effectiveTarget.getFullName() + " has reached max active cases ("
                                + autoAssignProperties.getMaxActiveCasesPerAgent() + ")."
                );
            }
        }

        if (existingCase == null) {
            CrmCase created = ensurePrimaryCaseForProposal(
                    proposal,
                    effectiveTarget,
                    actor,
                    false,
                    mode == OwnerAssignmentMode.REQUIRE_UNASSIGNED && !"ALREADY_ASSIGNED".equals(resolvedConflictCode)
                            ? "PIPELINE_CLAIM"
                            : ("MANUAL_BULK".equals(resolvedReason) ? "PIPELINE_BULK_ASSIGN" : "PIPELINE_ASSIGN"),
                    note != null && !note.isBlank() ? note : "CRM case linked on proposal ownership assignment"
            );
            EmployeeAccount attachedOwner = created.getAssignedEmployee();
            if (mode == OwnerAssignmentMode.REQUIRE_UNASSIGNED && attachedOwner != null) {
                boolean strictUnassigned = "ALREADY_ASSIGNED".equals(resolvedConflictCode);
                if (!attachedOwner.getId().equals(effectiveTarget.getId())) {
                    throw new LifecycleConflictException(
                            resolvedConflictCode,
                            "Proposal is already assigned to " + attachedOwner.getFullName()
                    );
                }
                if (strictUnassigned && !"PIPELINE_BULK_ASSIGN".equals(created.getSource())) {
                    throw new LifecycleConflictException(
                            resolvedConflictCode,
                            "Proposal is already assigned to " + attachedOwner.getFullName()
                    );
                }
            } else if (mode == OwnerAssignmentMode.ALLOW_ANY && attachedOwner != null && !attachedOwner.getId().equals(effectiveTarget.getId())) {
                created.setAssignedEmployee(effectiveTarget);
                if (created.getStatus() == CrmCaseStatus.OPEN) {
                    created.setStatus(CrmCaseStatus.IN_PROGRESS);
                }
                created = crmCaseRepository.saveAndFlush(created);
                recordOwnerAssignmentHistory(created, proposal, attachedOwner, effectiveTarget, actor, "REASSIGN", resolvedReason, note);
            }
            return created;
        }

        if (mode == OwnerAssignmentMode.REQUIRE_UNASSIGNED) {
            if (existingCase.getId() != null) {
                int claimedRows = crmCaseRepository.claimUnassignedCaseAtomically(
                        existingCase.getId(),
                        effectiveTarget,
                        Instant.now()
                );
                if (claimedRows == 0) {
                    if (entityManager != null && entityManager.contains(existingCase)) {
                        entityManager.refresh(existingCase);
                    }
                    Optional<CrmCase> reloaded = crmCaseRepository.findById(existingCase.getId());
                    EmployeeAccount concurrentOwner = reloaded.map(CrmCase::getAssignedEmployee).orElse(existingCase.getAssignedEmployee());
                    if (concurrentOwner != null && ("ALREADY_ASSIGNED".equals(resolvedConflictCode)
                            || !concurrentOwner.getId().equals(effectiveTarget.getId()))) {
                        throw new LifecycleConflictException(
                                resolvedConflictCode,
                                "Proposal was already assigned to " + concurrentOwner.getFullName()
                        );
                    }
                    existingCase.setAssignedEmployee(effectiveTarget);
                    if (existingCase.getStatus() == CrmCaseStatus.OPEN) {
                        existingCase.setStatus(CrmCaseStatus.IN_PROGRESS);
                    }
                    existingCase = crmCaseRepository.saveAndFlush(existingCase);
                } else {
                    existingCase = refreshManagedCase(existingCase, effectiveTarget);
                }
                proposal.setCrmCase(existingCase);
            } else {
                existingCase.setAssignedEmployee(effectiveTarget);
            }
            recordOwnerAssignmentHistory(
                    existingCase,
                    proposal,
                    null,
                    effectiveTarget,
                    actor,
                    "ALREADY_ASSIGNED".equals(resolvedConflictCode) ? "ASSIGN" : "CLAIM",
                    resolvedReason,
                    note
            );
            return existingCase;
        }

        if (mode == OwnerAssignmentMode.REQUIRE_EXPECTED_OWNER) {
            int updatedRows = existingCase.getId() != null
                    ? crmCaseRepository.reassignOwnedCaseAtomically(
                            existingCase.getId(),
                            expectedPreviousOwnerId,
                            effectiveTarget,
                            Instant.now()
                    )
                    : 0;
            if (updatedRows == 0) {
                throw new LifecycleConflictException(
                        resolvedConflictCode,
                        "Proposal owner changed concurrently before reassignment"
                );
            }
            existingCase = refreshManagedCase(existingCase, effectiveTarget);
            proposal.setCrmCase(existingCase);
            recordOwnerAssignmentHistory(existingCase, proposal, previousOwner, effectiveTarget, actor, "REASSIGN", resolvedReason, note);
            return existingCase;
        }

        boolean ownerChanged = previousOwner == null || !previousOwner.getId().equals(effectiveTarget.getId());
        if (ownerChanged) {
            String operation = previousOwner == null ? "ASSIGN" : "REASSIGN";
            existingCase.setAssignedEmployee(effectiveTarget);
            if (existingCase.getStatus() == CrmCaseStatus.OPEN) {
                existingCase.setStatus(CrmCaseStatus.IN_PROGRESS);
            }
            existingCase = crmCaseRepository.saveAndFlush(existingCase);
            proposal.setCrmCase(existingCase);
            recordOwnerAssignmentHistory(existingCase, proposal, previousOwner, effectiveTarget, actor, operation, resolvedReason, note);
        }

        return existingCase;
    }

    private CrmCase refreshManagedCase(CrmCase crmCase, EmployeeAccount expectedOwner) {
        if (entityManager != null && crmCase.getId() != null && entityManager.contains(crmCase)) {
            entityManager.refresh(crmCase);
            return crmCase;
        }
        if (crmCase.getId() != null) {
            Optional<CrmCase> reloaded = crmCaseRepository.findById(crmCase.getId());
            if (reloaded.isPresent()) {
                return reloaded.get();
            }
        }
        crmCase.setAssignedEmployee(expectedOwner);
        if (crmCase.getStatus() == CrmCaseStatus.OPEN) {
            crmCase.setStatus(CrmCaseStatus.IN_PROGRESS);
        }
        return crmCase;
    }

    /**
     * Backward-compatible overload for callers not specifying claimOnly.
     */
    @Transactional
    public CrmCase assignProposalOwner(
            Proposal proposal,
            EmployeeAccount targetOwner,
            EmployeeAccount actor,
            String note
    ) {
        return assignProposalOwner(proposal, targetOwner, actor, note, false);
    }

    /**
     * Dry-run-safe backfill for legacy proposals where {@code crm_case_id IS NULL}.
     * Dry-run mode performs zero writes and returns projected counts and sample proposal business IDs.
     */
    @Transactional
    public LegacyCaseBackfillResponse backfillLegacyProposalsWithoutCrmCase(
            boolean dryRun,
            boolean autoAssign,
            int limit,
            EmployeeAccount actor
    ) {
        if (proposalRepository == null) {
            throw new IllegalStateException("Proposal repository unavailable");
        }
        int safeLimit = Math.min(Math.max(limit, 1), 2000);
        long totalBefore = proposalRepository.countByCrmCaseIsNull();
        Page<Proposal> batch = proposalRepository.findByCrmCaseIsNullOrderByCreatedAtAsc(PageRequest.of(0, safeLimit));

        int linkedExisting = 0;
        int createdNew = 0;
        int autoAssigned = 0;
        int leftUnassigned = 0;
        int failed = 0;
        List<String> samples = new ArrayList<>();

        for (Proposal proposal : batch.getContent()) {
            if (samples.size() < 20) {
                samples.add(proposal.getBusinessId() != null ? proposal.getBusinessId() : proposal.getId().toString());
            }

            if (dryRun) {
                CrmCase existingActive = findBestExistingActiveCase(proposal.getFromProfile(), proposal.getToProfile());
                if (existingActive != null) {
                    linkedExisting++;
                    if (existingActive.getAssignedEmployee() != null) {
                        // Already owned by an agent on the existing active case.
                    } else if (autoAssign && peekBestAvailableAgentWithoutLock(proposal.getFromProfile(), proposal.getToProfile()) != null) {
                        autoAssigned++;
                    } else {
                        leftUnassigned++;
                    }
                } else {
                    createdNew++;
                    if (autoAssign && peekBestAvailableAgentWithoutLock(proposal.getFromProfile(), proposal.getToProfile()) != null) {
                        autoAssigned++;
                    } else {
                        leftUnassigned++;
                    }
                }
                continue;
            }

            try {
                CrmCase existingActive = findBestExistingActiveCase(proposal.getFromProfile(), proposal.getToProfile());
                boolean hadExisting = existingActive != null;
                boolean hadOwnerBefore = existingActive != null && existingActive.getAssignedEmployee() != null;
                CrmCase linked = ensurePrimaryCaseForProposal(
                        proposal,
                        null,
                        actor,
                        autoAssign,
                        "LEGACY_BACKFILL",
                        "Backfilled primary CRM case for legacy proposal"
                );
                proposalRepository.saveAndFlush(proposal);
                if (hadExisting) {
                    linkedExisting++;
                } else {
                    createdNew++;
                }
                if (!hadOwnerBefore && linked.getAssignedEmployee() != null) {
                    autoAssigned++;
                } else if (linked.getAssignedEmployee() == null) {
                    leftUnassigned++;
                }
            } catch (Exception ex) {
                failed++;
            }
        }

        long totalRemaining = dryRun ? totalBefore : proposalRepository.countByCrmCaseIsNull();

        if (!dryRun) {
            auditLogService.record(
                    AuditAction.SYSTEM_ACTION,
                    AuditEntityType.PROPOSAL,
                    actor != null ? actor.getId() : null,
                    "Legacy proposal CRM case backfill executed",
                    String.format(
                            "{\"operation\":\"LEGACY_CRM_CASE_BACKFILL\",\"reason\":\"AUTO\",\"scanned\":%d,\"linkedExisting\":%d,\"createdNew\":%d,\"autoAssigned\":%d,\"leftUnassigned\":%d,\"failed\":%d,\"remaining\":%d}",
                            batch.getNumberOfElements(), linkedExisting, createdNew, autoAssigned, leftUnassigned, failed, totalRemaining
                    )
            );
        }

        return LegacyCaseBackfillResponse.builder()
                .dryRun(dryRun)
                .applied(!dryRun)
                .totalMissingCrmCaseBefore(totalBefore)
                .scanned(batch.getNumberOfElements())
                .linkedExistingCase(linkedExisting)
                .createdNewCase(createdNew)
                .autoAssigned(autoAssigned)
                .leftUnassigned(leftUnassigned)
                .failed(failed)
                .totalRemainingMissingCrmCase(totalRemaining)
                .sampleProposalBusinessIds(samples)
                .build();
    }

    private EmployeeAccount peekBestAvailableAgentWithoutLock(UserProfile fromProfile, UserProfile toProfile) {
        if (!autoAssignProperties.isEnabled()) {
            return null;
        }
        List<EmployeeAccount> activeAgents = employeeAccountRepository
                .findByRoleAndStatusAndAccountStatusAndDeletedAtIsNullOrderByFullNameAsc(
                        EmployeeRole.CRM_AGENT, EmployeeStatus.ACTIVE, EmployeeAccountStatus.ACTIVE);
        if (activeAgents.isEmpty()) {
            return null;
        }
        Set<String> targetDistricts = collectDistricts(fromProfile, toProfile);
        Set<String> targetLanguages = collectLanguages(fromProfile, toProfile);
        Map<UUID, Long> load = loadActiveCaseCounts();
        for (EmployeeAccount agent : activeAgents) {
            if (load.getOrDefault(agent.getId(), 0L) >= autoAssignProperties.getMaxActiveCasesPerAgent()) {
                continue;
            }
            boolean match = matchesDistrict(agent.getAssignedDistrict(), targetDistricts)
                    || matchesLanguage(agent.getAssignedLanguages(), targetLanguages);
            if (!autoAssignProperties.isRequireRegionOrLanguageMatch() || match) {
                return agent;
            }
        }
        return null;
    }

    private CrmCase findBestExistingActiveCase(UserProfile fromProfile, UserProfile toProfile) {
        CrmCase fromCase = findActiveCaseForProfile(fromProfile);
        CrmCase toCase = findActiveCaseForProfile(toProfile);

        if (fromCase != null && fromCase.getAssignedEmployee() != null) {
            return fromCase;
        }
        if (toCase != null && toCase.getAssignedEmployee() != null) {
            return toCase;
        }
        return fromCase != null ? fromCase : toCase;
    }

    private CrmCase findActiveCaseForProfile(UserProfile profile) {
        if (profile == null || profile.getUserAccount() == null) {
            return null;
        }
        return crmCaseRepository
                .findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(profile.getUserAccount().getId(), ACTIVE_CASE_STATUSES)
                .orElse(null);
    }

    private Map<UUID, Long> loadActiveCaseCounts() {
        List<Object[]> rows = crmCaseRepository.countActiveCasesGroupedByEmployee(ACTIVE_CASE_STATUSES);
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            if (row[0] instanceof UUID id && row[1] instanceof Number num) {
                counts.put(id, num.longValue());
            }
        }
        return counts;
    }

    private Set<String> collectDistricts(UserProfile fromProfile, UserProfile toProfile) {
        Set<String> districts = new LinkedHashSet<>();
        addParentDistrict(fromProfile, districts);
        addParentDistrict(toProfile, districts);
        return districts;
    }

    private void addParentDistrict(UserProfile profile, Set<String> districts) {
        if (profile == null || profile.getUserAccount() == null) {
            return;
        }
        parentProfileRepository.findByUserAccountId(profile.getUserAccount().getId())
                .map(ParentProfile::getDistrict)
                .map(this::normalizeToken)
                .ifPresent(districts::add);
    }

    private Set<String> collectLanguages(UserProfile fromProfile, UserProfile toProfile) {
        Set<String> languages = new LinkedHashSet<>();
        addNormalizedToken(fromProfile != null ? fromProfile.getMotherTongue() : null, languages);
        addNormalizedToken(toProfile != null ? toProfile.getMotherTongue() : null, languages);
        return languages;
    }

    private boolean matchesDistrict(String agentDistrict, Set<String> targetDistricts) {
        String normalized = normalizeToken(agentDistrict);
        return normalized != null && targetDistricts.contains(normalized);
    }

    private boolean matchesLanguage(String agentLanguages, Set<String> targetLanguages) {
        if (agentLanguages == null || agentLanguages.isBlank() || targetLanguages.isEmpty()) {
            return false;
        }
        Set<String> agentSet = parseLanguageTokens(agentLanguages).stream()
                .map(t -> t.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        for (String target : targetLanguages) {
            if (agentSet.contains(target)) {
                return true;
            }
        }
        return false;
    }

    private void addNormalizedToken(String raw, Set<String> target) {
        String normalized = normalizeToken(raw);
        if (normalized != null) {
            target.add(normalized);
        }
    }

    private String normalizeToken(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : trimmed;
    }

    private CrmCaseStage resolveStageForProposal(ProposalStatus status) {
        if (status == null) {
            return CrmCaseStage.MATCH_SUGGESTED;
        }
        return switch (status) {
            case SENT -> CrmCaseStage.MATCH_SUGGESTED;
            case VIEWED, INTERESTED, SHORTLISTED, ACCEPTED -> CrmCaseStage.FAMILY_INTERESTED;
            case MEETING_DISCUSSION -> CrmCaseStage.PROFILE_DISCUSSION;
            case NOT_INTERESTED, REJECTED, CANCELLED, EXPIRED -> CrmCaseStage.FOLLOW_UP;
        };
    }

    private String buildCaseSummary(Proposal proposal, String summaryNote) {
        if (summaryNote != null && !summaryNote.isBlank()) {
            String trimmed = summaryNote.trim();
            return trimmed.length() > 300 ? trimmed.substring(0, 300) : trimmed;
        }
        String ref = proposal.getBusinessId() != null ? proposal.getBusinessId() : "Formal Rishta";
        String fromName = proposal.getFromProfile() != null && proposal.getFromProfile().getCandidateFirstName() != null
                ? proposal.getFromProfile().getCandidateFirstName()
                : "Family A";
        String toName = proposal.getToProfile() != null && proposal.getToProfile().getCandidateFirstName() != null
                ? proposal.getToProfile().getCandidateFirstName()
                : "Family B";
        String summary = "Rishta coordination for " + fromName + " -> " + toName + " (" + ref + ")";
        return summary.length() > 300 ? summary.substring(0, 300) : summary;
    }

    private String buildCaseCreatedDescription(Proposal proposal, EmployeeAccount owner) {
        String proposalRef = proposal.getBusinessId() != null ? proposal.getBusinessId() : String.valueOf(proposal.getId());
        String ownerText = owner != null ? owner.getFullName() : "Unassigned queue";
        return "Primary CRM case linked to proposal " + proposalRef + " (owner: " + ownerText + ").";
    }

    private void recordOwnerAssignmentHistory(
            CrmCase crmCase,
            Proposal proposal,
            EmployeeAccount previousOwner,
            EmployeeAccount newOwner,
            EmployeeAccount actor,
            String operation,
            String reasonCode,
            String note
    ) {
        String actorName = actor != null ? actor.getFullName() : "System";
        String oldName = previousOwner != null ? previousOwner.getFullName() : "Unassigned";
        String newName = newOwner.getFullName();
        String description = String.format(
                "[%s/%s] CRM owner changed from %s to %s%s",
                reasonCode,
                operation,
                oldName,
                newName,
                (note != null && !note.isBlank() ? ". Note: " + note.trim() : "")
        );

        saveTimeline(crmCase, CrmTimelineEventType.CRM_ASSIGNED, "CRM owner assigned", description, actorName, oldName, newName);

        String metadata = buildAssignmentMetadataJson(actor, previousOwner, newOwner, operation, reasonCode, proposal, crmCase, note);

        auditLogService.record(
                AuditAction.CRM_CASE_ASSIGNED,
                AuditEntityType.CRM_CASE,
                crmCase.getId(),
                description,
                metadata
        );

        if (proposal != null && proposal.getId() != null) {
            auditLogService.record(
                    AuditAction.CRM_CASE_ASSIGNED,
                    AuditEntityType.PROPOSAL,
                    proposal.getId(),
                    description,
                    metadata
            );
        }
    }

    private String buildAssignmentMetadataJson(
            EmployeeAccount actor,
            EmployeeAccount previousOwner,
            EmployeeAccount newOwner,
            String operation,
            String reasonCode,
            Proposal proposal,
            CrmCase crmCase,
            String note
    ) {
        return String.format(
                "{\"operation\":%s,\"reason\":%s,\"actor\":%s,\"actorId\":%s,\"timestamp\":%s,\"previousOwner\":%s,\"previousOwnerId\":%s,\"newOwner\":%s,\"newOwnerId\":%s,\"proposalId\":%s,\"proposalBusinessId\":%s,\"crmCaseId\":%s,\"crmCaseBusinessId\":%s,\"note\":%s}",
                jsonString(operation),
                jsonString(reasonCode),
                jsonString(actor != null ? actor.getFullName() : "System"),
                jsonString(actor != null && actor.getId() != null ? actor.getId().toString() : null),
                jsonString(Instant.now().toString()),
                jsonString(previousOwner != null ? previousOwner.getFullName() : null),
                jsonString(previousOwner != null && previousOwner.getId() != null ? previousOwner.getId().toString() : null),
                jsonString(newOwner != null ? newOwner.getFullName() : null),
                jsonString(newOwner != null && newOwner.getId() != null ? newOwner.getId().toString() : null),
                jsonString(proposal != null && proposal.getId() != null ? proposal.getId().toString() : null),
                jsonString(proposal != null ? proposal.getBusinessId() : null),
                jsonString(crmCase != null && crmCase.getId() != null ? crmCase.getId().toString() : null),
                jsonString(crmCase != null ? crmCase.getBusinessId() : null),
                jsonString(note != null && !note.isBlank() ? note.trim() : null)
        );
    }

    private String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", " ")
                .replace("\n", " ") + "\"";
    }

    private void saveTimeline(
            CrmCase crmCase,
            CrmTimelineEventType eventType,
            String title,
            String description,
            String actorName,
            String oldValue,
            String newValue
    ) {
        CrmCaseTimeline timeline = new CrmCaseTimeline();
        timeline.setCrmCase(crmCase);
        timeline.setEventType(eventType);
        timeline.setTitle(title);
        timeline.setDescription(description);
        timeline.setActorName(actorName != null ? actorName : "System");
        timeline.setOldValue(oldValue);
        timeline.setNewValue(newValue);
        crmCaseTimelineRepository.save(timeline);
    }
}
