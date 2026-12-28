package com.shadiwaley.server.proposal.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.chat.application.service.FamilyChatService;
import com.shadiwaley.server.chat.domain.ChatRoomStatus;
import com.shadiwaley.server.chat.infrastructure.entity.FamilyChatRoom;
import com.shadiwaley.server.chat.infrastructure.repository.FamilyChatRoomRepository;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.domain.CrmCaseStage;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.domain.CrmTimelineEventType;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.milestone.application.service.RelationshipMilestoneService;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.entity.ProposalStatusHistory;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalStatusHistoryRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import com.shadiwaley.server.subscription.application.service.SubscriptionService;
import com.shadiwaley.server.subscription.domain.SubscriptionFeature;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import jakarta.persistence.EntityNotFoundException;
import lombok.Builder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ProposalLifecycleService {

    private final ProposalRepository proposalRepository;
    private final ProposalStatusHistoryRepository proposalStatusHistoryRepository;
    private final ProposalTransitionPolicy transitionPolicy;
    private final ProposalTimelineService proposalTimelineService;
    private final CrmCaseRepository crmCaseRepository;
    private final RishtaRequestRepository rishtaRequestRepository;
    private final FamilyChatService familyChatService;
    private final SubscriptionService subscriptionService;
    private final AuditLogService auditLogService;
    private final FamilyConsentService familyConsentService;
    private final UserSafetyService userSafetyService;
    private final MutualInterestService mutualInterestService;
    private RelationshipMilestoneService relationshipMilestoneService;
    private FamilyChatRoomRepository familyChatRoomRepository;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setRelationshipMilestoneService(@Lazy RelationshipMilestoneService relationshipMilestoneService) {
        this.relationshipMilestoneService = relationshipMilestoneService;
    }

    @Autowired(required = false)
    public void setFamilyChatRoomRepository(FamilyChatRoomRepository familyChatRoomRepository) {
        this.familyChatRoomRepository = familyChatRoomRepository;
    }

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    public ProposalLifecycleService(
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalTransitionPolicy transitionPolicy,
            ProposalTimelineService proposalTimelineService,
            CrmCaseRepository crmCaseRepository,
            RishtaRequestRepository rishtaRequestRepository,
            FamilyChatService familyChatService,
            SubscriptionService subscriptionService,
            AuditLogService auditLogService
    ) {
        this(
                proposalRepository,
                proposalStatusHistoryRepository,
                transitionPolicy,
                proposalTimelineService,
                crmCaseRepository,
                rishtaRequestRepository,
                familyChatService,
                subscriptionService,
                auditLogService,
                null,
                null,
                null
        );
    }

    @Autowired
    public ProposalLifecycleService(
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalTransitionPolicy transitionPolicy,
            ProposalTimelineService proposalTimelineService,
            CrmCaseRepository crmCaseRepository,
            RishtaRequestRepository rishtaRequestRepository,
            FamilyChatService familyChatService,
            SubscriptionService subscriptionService,
            AuditLogService auditLogService,
            FamilyConsentService familyConsentService,
            UserSafetyService userSafetyService,
            MutualInterestService mutualInterestService
    ) {
        this.proposalRepository = proposalRepository;
        this.proposalStatusHistoryRepository = proposalStatusHistoryRepository;
        this.transitionPolicy = transitionPolicy;
        this.proposalTimelineService = proposalTimelineService;
        this.crmCaseRepository = crmCaseRepository;
        this.rishtaRequestRepository = rishtaRequestRepository;
        this.familyChatService = familyChatService;
        this.subscriptionService = subscriptionService;
        this.auditLogService = auditLogService;
        this.familyConsentService = familyConsentService;
        this.userSafetyService = userSafetyService;
        this.mutualInterestService = mutualInterestService;
    }

    @Builder
    public record TransitionCommand(
            UUID proposalId,
            ProposalStatus targetStatus,
            String note,
            LifecycleActorType actorType,
            EmployeeAccount actorEmployee,
            UserAccount actorUser,
            String actorDisplayName,
            boolean pipelineContext,
            boolean syncLinkedRishtaRequest,
            FamilyConsentAuthorization actorAuthorization,
            Boolean recipientWaliAuthorizationConfirmed,
            String recipientGuardianName,
            ParentRelation recipientGuardianRelation,
            String recipientAuthorizationSource,
            String recipientEvidenceReference,
            String recipientConsentScope,
            Instant recipientAuthorizedAt,
            boolean superAdminOverrideLock,
            String lockOverrideReason
    ) {
    }

    public record TransitionResult(
            Proposal proposal,
            ProposalStatus previousStatus,
            ProposalStatus currentStatus,
            boolean idempotentReplay,
            Instant updatedAt,
            String actorName
    ) {
    }

    @Transactional
    public TransitionResult transition(TransitionCommand command) {
        Proposal proposal = proposalRepository.findById(command.proposalId())
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        return applyTransition(proposal, command);
    }

    @Transactional
    public TransitionResult applyTransition(Proposal proposal, TransitionCommand command) {
        ProposalStatus oldStatus = proposal.getStatus();
        ProposalStatus targetStatus = command.targetStatus();
        String trimmedNote = trimToNull(command.note());

        if (oldStatus == targetStatus) {
            Instant effectiveUpdatedAt = proposal.getLastUpdatedAt() != null
                    ? proposal.getLastUpdatedAt()
                    : proposal.getUpdatedAt();
            return new TransitionResult(
                    proposal,
                    oldStatus,
                    oldStatus,
                    true,
                    effectiveUpdatedAt,
                    resolveActorName(command)
            );
        }

        if (proposal.isPaused() && targetStatus != ProposalStatus.CANCELLED) {
            boolean superAdminLockOverride = targetStatus == ProposalStatus.ACCEPTED
                    && command.superAdminOverrideLock()
                    && command.actorType() == LifecycleActorType.EMPLOYEE
                    && command.actorEmployee() != null
                    && command.actorEmployee().getRole() == EmployeeRole.SUPER_ADMIN;
            if (!superAdminLockOverride) {
                throw new LifecycleConflictException(
                        "PROPOSAL_PAUSED",
                        "This proposal is currently paused for CRM review. Resume or cancel it before changing stage."
                );
            }
        }

        transitionPolicy.validateTransition(oldStatus, targetStatus, trimmedNote);

        Instant now = Instant.now();
        String actorName = resolveActorName(command);
        LifecycleActorType actorType = command.actorType() != null
                ? command.actorType()
                : LifecycleActorType.SYSTEM;

        FamilyConsentAuthorization recordedAuth = command.actorAuthorization();
        if (targetStatus == ProposalStatus.INTERESTED && profileAvailabilityService != null) {
            profileAvailabilityService.assertProfilesAvailableForProposalTransition(
                    proposal,
                    actorType != LifecycleActorType.EMPLOYEE,
                    "INTERESTED"
            );
        }
        if (targetStatus == ProposalStatus.ACCEPTED) {
            assertProfilesEligibleForAcceptance(proposal);
            recordedAuth = enforcePhase2AcceptanceAuthorizations(proposal, command, recordedAuth);
            if (profileAvailabilityService != null) {
                profileAvailabilityService.lockPairAndPauseOthersOnAccepted(
                        proposal,
                        actorType,
                        command.actorEmployee(),
                        actorName,
                        command.superAdminOverrideLock(),
                        command.lockOverrideReason()
                );
            }
        }

        proposal.setStatus(targetStatus);
        if ((targetStatus == ProposalStatus.CANCELLED || targetStatus == ProposalStatus.ACCEPTED) && proposal.isPaused()) {
            proposal.setPaused(false);
            proposal.setPausedByProposal(null);
            proposal.setPausedAt(null);
            proposal.setPausedReason(null);
        }
        proposal.setLastStatusAt(now);
        proposal.setLastUpdatedAt(now);
        proposal.setUpdatedAt(now);
        proposal.setLastUpdatedByActorType(actorType);
        proposal.setLastUpdatedByName(actorName);

        if (actorType == LifecycleActorType.EMPLOYEE) {
            proposal.setLastUpdatedByEmployee(command.actorEmployee());
            proposal.setLastUpdatedByUser(null);
        } else if (actorType == LifecycleActorType.CUSTOMER || actorType == LifecycleActorType.GUARDIAN) {
            proposal.setLastUpdatedByEmployee(null);
            proposal.setLastUpdatedByUser(command.actorUser());
        } else {
            proposal.setLastUpdatedByEmployee(null);
            proposal.setLastUpdatedByUser(null);
        }

        if (targetStatus == ProposalStatus.VIEWED && proposal.getViewedAt() == null) {
            proposal.setViewedAt(now);
        }

        if (transitionPolicy.isTerminal(targetStatus) && trimmedNote != null) {
            proposal.setClosedReason(trimmedNote);
        }

        Proposal saved = proposalRepository.saveAndFlush(proposal);

        recordStatusHistory(
                saved,
                targetStatus,
                trimmedNote != null
                        ? trimmedNote
                        : (command.pipelineContext()
                        ? "Pipeline changed from " + oldStatus + " to " + targetStatus
                        : "Proposal status changed from " + oldStatus + " to " + targetStatus),
                actorType,
                command.actorEmployee(),
                command.actorUser(),
                actorName
        );

        if (saved.getCrmCase() != null) {
            syncCrmCaseWithProposalStatus(saved.getCrmCase(), targetStatus, trimmedNote);
            recordCrmTimeline(saved, oldStatus, targetStatus, trimmedNote, command.pipelineContext(), command.actorEmployee(), actorName);
        }

        if (command.syncLinkedRishtaRequest() && saved.getRishtaRequest() != null) {
            syncLinkedRishtaRequest(saved.getRishtaRequest(), targetStatus, now);
        }

        if (transitionPolicy.isTerminal(targetStatus)) {
            closeLinkedChatRoomOnTermination(saved, actorType, trimmedNote);
        }

        if (mutualInterestService != null) {
            UUID actingProfileId = resolveActingProfileId(saved, command);
            mutualInterestService.syncFromProposal(saved, recordedAuth, actingProfileId, actorType);
        }

        if (relationshipMilestoneService != null && transitionPolicy.isTerminal(targetStatus)) {
            relationshipMilestoneService.handleProposalTerminated(
                    saved,
                    actorType,
                    command.actorEmployee(),
                    command.actorUser(),
                    actorName,
                    trimmedNote
            );
        }

        if (profileAvailabilityService != null
                && oldStatus == ProposalStatus.ACCEPTED
                && transitionPolicy.isTerminal(targetStatus)) {
            profileAvailabilityService.releaseOrFinalizeOnOutcome(
                    saved,
                    ProfileAvailabilityService.OutcomeLockAction.RELEASE,
                    trimmedNote != null ? trimmedNote : "Confirmed rishta closed with status " + targetStatus.name(),
                    actorType,
                    command.actorEmployee()
            );
        }

        recordAudit(saved, oldStatus, targetStatus, command.pipelineContext());

        return new TransitionResult(
                saved,
                oldStatus,
                targetStatus,
                false,
                now,
                actorName
        );
    }

    public void syncCrmCaseWithProposalStatus(
            CrmCase crmCase,
            ProposalStatus status,
            String note
    ) {
        if (crmCase == null) {
            return;
        }

        crmCase.setLastOutcome(
                note != null && !note.isBlank()
                        ? note
                        : "Proposal status changed to " + status
        );

        // Preserve explicit CRM case closure; only advance active cases cleanly.
        // CRITICAL Phase 1B invariant: ACCEPTED must NEVER mark CrmCase as CLOSED_SUCCESS / CLOSED.
        if (crmCase.getStatus() == CrmCaseStatus.CLOSED || crmCase.getStatus() == CrmCaseStatus.RESOLVED) {
            crmCaseRepository.save(crmCase);
            return;
        }

        switch (status) {
            case SENT -> {
                crmCase.setStage(CrmCaseStage.MATCH_SUGGESTED);
                crmCase.setStatus(CrmCaseStatus.IN_PROGRESS);
            }
            case VIEWED, INTERESTED, SHORTLISTED -> {
                crmCase.setStage(CrmCaseStage.FAMILY_INTERESTED);
                crmCase.setStatus(CrmCaseStatus.IN_PROGRESS);
            }
            case MEETING_DISCUSSION -> {
                crmCase.setStage(CrmCaseStage.PROFILE_DISCUSSION);
                crmCase.setStatus(CrmCaseStatus.IN_PROGRESS);
            }
            case ACCEPTED -> {
                crmCase.setStage(CrmCaseStage.FAMILY_INTERESTED);
                crmCase.setStatus(CrmCaseStatus.IN_PROGRESS);
                crmCase.setLastOutcome(
                        note != null && !note.isBlank()
                                ? note
                                : "Proposal accepted by family (CRM case remains active for coordination)"
                );
            }
            case NOT_INTERESTED, REJECTED, CANCELLED, EXPIRED -> {
                crmCase.setStage(CrmCaseStage.FOLLOW_UP);
                crmCase.setStatus(CrmCaseStatus.IN_PROGRESS);
            }
        }

        crmCaseRepository.save(crmCase);
    }

    private void syncLinkedRishtaRequest(
            RishtaRequest rishtaRequest,
            ProposalStatus proposalStatus,
            Instant now
    ) {
        if (rishtaRequest == null) {
            return;
        }
        if (proposalStatus == ProposalStatus.CANCELLED && rishtaRequest.getStatus() == RishtaRequestStatus.ACCEPTED) {
            rishtaRequest.setStatus(RishtaRequestStatus.CANCELLED);
            rishtaRequest.setCancelledAt(now);
            rishtaRequest.setChatEnabled(false);
            rishtaRequestRepository.save(rishtaRequest);
            return;
        }
        if (rishtaRequest.getStatus() != RishtaRequestStatus.PENDING) {
            return;
        }

        switch (proposalStatus) {
            case ACCEPTED -> {
                rishtaRequest.setStatus(RishtaRequestStatus.ACCEPTED);
                rishtaRequest.setAcceptedAt(now);
                boolean chatEntitled = hasChatFeature(rishtaRequest.getSenderUser().getId());
                rishtaRequest.setChatEnabled(chatEntitled);
                RishtaRequest saved = rishtaRequestRepository.save(rishtaRequest);
                if (chatEntitled) {
                    familyChatService.createRoomForAcceptedRishta(saved);
                    subscriptionService.incrementChatRoomUsage(saved.getSenderUser().getId());
                }
            }
            case REJECTED, NOT_INTERESTED -> {
                rishtaRequest.setStatus(RishtaRequestStatus.REJECTED);
                rishtaRequest.setRejectedAt(now);
                rishtaRequestRepository.save(rishtaRequest);
            }
            case CANCELLED -> {
                rishtaRequest.setStatus(RishtaRequestStatus.CANCELLED);
                rishtaRequest.setCancelledAt(now);
                rishtaRequestRepository.save(rishtaRequest);
            }
            case EXPIRED -> {
                rishtaRequest.setStatus(RishtaRequestStatus.EXPIRED);
                rishtaRequestRepository.save(rishtaRequest);
            }
            default -> {
            }
        }
    }

    private void closeLinkedChatRoomOnTermination(
            Proposal proposal,
            LifecycleActorType actorType,
            String reason
    ) {
        if (familyChatRoomRepository == null || proposal == null) {
            return;
        }
        FamilyChatRoom room = familyChatRoomRepository.findByProposalId(proposal.getId())
                .orElseGet(() -> proposal.getRishtaRequest() != null
                        ? familyChatRoomRepository.findByRishtaRequestId(proposal.getRishtaRequest().getId()).orElse(null)
                        : null);
        if (room == null) {
            return;
        }
        ChatRoomStatus current = room.getStatus();
        if (current != ChatRoomStatus.CLOSED_REJECTED
                && current != ChatRoomStatus.CLOSED_BY_ADMIN
                && current != ChatRoomStatus.CLOSED_SUCCESS
                && current != ChatRoomStatus.CLOSED) {
            room.setStatus(actorType == LifecycleActorType.EMPLOYEE
                    ? ChatRoomStatus.CLOSED_BY_ADMIN
                    : ChatRoomStatus.CLOSED_REJECTED);
            room.setClosedAt(Instant.now());
            familyChatRoomRepository.save(room);
        }
    }

    private boolean hasChatFeature(UUID senderUserId) {
        try {
            subscriptionService.validateFeatureAccess(senderUserId, SubscriptionFeature.CHAT_ROOM);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private void assertProfilesEligibleForAcceptance(Proposal proposal) {
        if (!isProfileEligible(proposal.getFromProfile()) || !isProfileEligible(proposal.getToProfile())) {
            throw new IllegalArgumentException("Both profiles must remain LIVE or VERIFIED to accept a proposal.");
        }
        if (userSafetyService != null
                && proposal.getFromProfile().getUserAccount() != null
                && proposal.getToProfile().getUserAccount() != null
                && userSafetyService.isBlockedBetween(
                proposal.getFromProfile().getUserAccount().getId(),
                proposal.getToProfile().getUserAccount().getId())) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_BLOCKED",
                    "Cannot accept proposal due to a safety block between families."
            );
        }
        if (familyConsentService != null
                && (familyConsentService.isConsentWithdrawnBetween(proposal.getFromProfile().getId(), proposal.getToProfile().getId())
                || familyConsentService.isConsentWithdrawnForProfile(proposal.getFromProfile())
                || familyConsentService.isConsentWithdrawnForProfile(proposal.getToProfile()))) {
            throw new LifecycleConflictException(
                    "CONSENT_WITHDRAWN",
                    "Cannot accept proposal because family or guardian consent has been withdrawn."
            );
        }
    }

    private FamilyConsentAuthorization enforcePhase2AcceptanceAuthorizations(
            Proposal proposal,
            TransitionCommand command,
            FamilyConsentAuthorization existingActorAuth
    ) {
        if (familyConsentService == null) {
            return existingActorAuth;
        }
        UserProfile fromProfile = proposal.getFromProfile();
        UserProfile toProfile = proposal.getToProfile();
        familyConsentService.requireCompleteParentProfile(fromProfile);
        familyConsentService.requireCompleteParentProfile(toProfile);

        // Sending family must still hold active authorization (unless customer-originated pre-Phase-2 grandfathered record)
        if (!familyConsentService.hasActiveAuthorizationForPair(fromProfile, toProfile.getId())
                && proposal.getCreatedAt() != null
                && existingActorAuth == null
                && command.actorType() == LifecycleActorType.EMPLOYEE) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Initiating family " + fromProfile.getDisplayId() + " lacks active Family / Wali authorization."
            );
        }

        if (command.actorType() == LifecycleActorType.EMPLOYEE) {
            boolean recipientAuthorized = familyConsentService.hasActiveAuthorizationForPair(toProfile, fromProfile.getId());
            if (!recipientAuthorized) {
                if (!Boolean.TRUE.equals(command.recipientWaliAuthorizationConfirmed())) {
                    throw new LifecycleConflictException(
                            "GUARDIAN_AUTHORIZATION_REQUIRED",
                            "Recipient family " + toProfile.getDisplayId() + " has not authorized acceptance. Provide verified Wali confirmation & evidence or have the customer accept in-app."
                    );
                }
                return familyConsentService.recordCrmAssistedAuthorization(
                        toProfile,
                        fromProfile,
                        command.actorEmployee(),
                        true,
                        command.recipientGuardianName(),
                        command.recipientGuardianRelation(),
                        command.recipientAuthorizationSource(),
                        command.recipientEvidenceReference(),
                        command.recipientConsentScope() != null ? command.recipientConsentScope() : "FORMAL_PROPOSAL_ACCEPTANCE",
                        AuthorizedActionType.ACCEPT_RISHTA_REQUEST,
                        command.recipientAuthorizedAt(),
                        null,
                        null,
                        proposal
                );
            }
        }
        return existingActorAuth;
    }

    private UUID resolveActingProfileId(Proposal saved, TransitionCommand command) {
        if (command.actorUser() != null) {
            UUID uId = command.actorUser().getId();
            if (saved.getFromProfile() != null && saved.getFromProfile().getUserAccount() != null
                    && uId.equals(saved.getFromProfile().getUserAccount().getId())) {
                return saved.getFromProfile().getId();
            }
            if (saved.getToProfile() != null && saved.getToProfile().getUserAccount() != null
                    && uId.equals(saved.getToProfile().getUserAccount().getId())) {
                return saved.getToProfile().getId();
            }
        }
        return command.targetStatus() == ProposalStatus.ACCEPTED || command.targetStatus() == ProposalStatus.REJECTED
                ? (saved.getToProfile() != null ? saved.getToProfile().getId() : null)
                : (saved.getFromProfile() != null ? saved.getFromProfile().getId() : null);
    }

    private boolean isProfileEligible(UserProfile profile) {
        return profile != null
                && (profile.getProfileStatus() == ProfileStatus.LIVE
                || profile.getProfileStatus() == ProfileStatus.VERIFIED);
    }

    private void recordStatusHistory(
            Proposal proposal,
            ProposalStatus status,
            String note,
            LifecycleActorType actorType,
            EmployeeAccount actorEmployee,
            UserAccount actorUser,
            String actorName
    ) {
        ProposalStatusHistory history = new ProposalStatusHistory();
        history.setProposal(proposal);
        history.setStatus(status);
        history.setNote(note);
        history.setActorType(actorType);
        history.setActorEmployee(actorType == LifecycleActorType.EMPLOYEE ? actorEmployee : null);
        history.setActorUser(
                (actorType == LifecycleActorType.CUSTOMER || actorType == LifecycleActorType.GUARDIAN)
                        ? actorUser
                        : null
        );
        history.setActorName(actorName);
        proposalStatusHistoryRepository.save(history);
    }

    private void recordCrmTimeline(
            Proposal saved,
            ProposalStatus oldStatus,
            ProposalStatus targetStatus,
            String note,
            boolean pipelineContext,
            EmployeeAccount actorEmployee,
            String actorName
    ) {
        CrmTimelineEventType eventType = pipelineContext
                ? resolvePipelineTimelineEvent(targetStatus)
                : resolveProposalTimelineEvent(targetStatus);

        String title = pipelineContext ? "Pipeline stage changed" : resolveProposalTimelineTitle(targetStatus);
        String description = "Proposal "
                + (saved.getBusinessId() != null ? saved.getBusinessId() : saved.getId())
                + " changed from "
                + (oldStatus != null ? oldStatus.name() : "NONE")
                + " to "
                + targetStatus.name()
                + (note != null ? ". Note: " + note : "");

        proposalTimelineService.addProposalTimeline(
                saved.getCrmCase(),
                eventType,
                title,
                description,
                saved
        );
    }

    private void recordAudit(
            Proposal proposal,
            ProposalStatus oldStatus,
            ProposalStatus targetStatus,
            boolean pipelineContext
    ) {
        AuditAction action;
        if (pipelineContext) {
            action = switch (targetStatus) {
                case ACCEPTED -> AuditAction.PIPELINE_ACCEPTED;
                case REJECTED, NOT_INTERESTED -> AuditAction.PIPELINE_REJECTED;
                case CANCELLED, EXPIRED -> AuditAction.PIPELINE_CLOSED;
                default -> AuditAction.PIPELINE_STAGE_CHANGED;
            };
        } else {
            action = AuditAction.PIPELINE_STAGE_CHANGED;
        }

        auditLogService.record(
                action,
                AuditEntityType.PROPOSAL,
                proposal.getId(),
                "Proposal status changed from "
                        + (oldStatus != null ? oldStatus.name() : "NONE")
                        + " to "
                        + targetStatus.name()
        );
    }

    private CrmTimelineEventType resolvePipelineTimelineEvent(ProposalStatus status) {
        return switch (status) {
            case ACCEPTED -> CrmTimelineEventType.PIPELINE_ACCEPTED;
            case REJECTED, NOT_INTERESTED -> CrmTimelineEventType.PIPELINE_REJECTED;
            case CANCELLED, EXPIRED -> CrmTimelineEventType.PIPELINE_CLOSED;
            default -> CrmTimelineEventType.PIPELINE_STAGE_CHANGED;
        };
    }

    private CrmTimelineEventType resolveProposalTimelineEvent(ProposalStatus status) {
        return switch (status) {
            case SENT -> CrmTimelineEventType.PROPOSAL_SENT;
            case VIEWED -> CrmTimelineEventType.PROPOSAL_VIEWED;
            case INTERESTED -> CrmTimelineEventType.PROPOSAL_INTERESTED;
            case SHORTLISTED -> CrmTimelineEventType.PROPOSAL_SHORTLISTED;
            case MEETING_DISCUSSION -> CrmTimelineEventType.PROPOSAL_MEETING_DISCUSSION;
            case ACCEPTED -> CrmTimelineEventType.PROPOSAL_ACCEPTED;
            case REJECTED -> CrmTimelineEventType.PROPOSAL_REJECTED;
            case NOT_INTERESTED -> CrmTimelineEventType.PROPOSAL_NOT_INTERESTED;
            case CANCELLED -> CrmTimelineEventType.PROPOSAL_CANCELLED;
            case EXPIRED -> CrmTimelineEventType.PROPOSAL_EXPIRED;
        };
    }

    private String resolveProposalTimelineTitle(ProposalStatus status) {
        return switch (status) {
            case SENT -> "Proposal sent";
            case VIEWED -> "Proposal viewed";
            case INTERESTED -> "Family interested";
            case SHORTLISTED -> "Proposal shortlisted";
            case MEETING_DISCUSSION -> "Meeting discussion started";
            case ACCEPTED -> "Proposal accepted";
            case REJECTED -> "Proposal rejected";
            case NOT_INTERESTED -> "Family not interested";
            case CANCELLED -> "Proposal cancelled";
            case EXPIRED -> "Proposal expired";
        };
    }

    private String resolveActorName(TransitionCommand command) {
        if (command.actorDisplayName() != null && !command.actorDisplayName().isBlank()) {
            return command.actorDisplayName().trim();
        }
        if (command.actorEmployee() != null) {
            return command.actorEmployee().getFullName();
        }
        if (command.actorUser() != null) {
            return command.actorUser().getPhone() != null ? "Customer (" + command.actorUser().getPhone() + ")" : "Customer";
        }
        return "System";
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
