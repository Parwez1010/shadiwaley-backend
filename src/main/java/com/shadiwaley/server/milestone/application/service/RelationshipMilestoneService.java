package com.shadiwaley.server.milestone.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.common.businessid.BusinessIdGeneratorService;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.domain.CrmCaseStage;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.domain.CrmFollowUpChannel;
import com.shadiwaley.server.crm.domain.CrmFollowUpStatus;
import com.shadiwaley.server.crm.domain.CrmTimelineEventType;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.entity.CrmFollowUp;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmFollowUpRepository;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.milestone.domain.*;
import com.shadiwaley.server.milestone.dto.request.*;
import com.shadiwaley.server.milestone.dto.response.*;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMeeting;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneEvent;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.milestone.infrastructure.repository.RelationshipMeetingRepository;
import com.shadiwaley.server.milestone.infrastructure.repository.RelationshipMilestoneEventRepository;
import com.shadiwaley.server.milestone.infrastructure.repository.RelationshipMilestoneStateRepository;
import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.application.service.ProposalLifecycleService;
import com.shadiwaley.server.proposal.application.service.ProposalTimelineService;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelinePermissionService;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import com.shadiwaley.server.security.AuthUser;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RelationshipMilestoneService {

    private static final List<MeetingStatus> OPEN_MEETING_STATUSES = List.of(
            MeetingStatus.PROPOSED,
            MeetingStatus.AWAITING_CONFIRMATION,
            MeetingStatus.SCHEDULED,
            MeetingStatus.POSTPONED
    );

    private final ProposalRepository proposalRepository;
    private final RelationshipMilestoneStateRepository stateRepository;
    private final RelationshipMeetingRepository meetingRepository;
    private final RelationshipMilestoneEventRepository eventRepository;
    private final MilestonePersistenceHelper persistenceHelper;
    private final RelationshipStageResolver stageResolver;
    private final FamilyConsentService familyConsentService;
    private final UserSafetyService userSafetyService;
    private final RishtaPipelinePermissionService permissionService;
    private final UserAccountRepository userAccountRepository;
    private final CrmFollowUpRepository followUpRepository;
    private final ProposalTimelineService proposalTimelineService;
    private final AuditLogService auditLogService;

    private ProposalLifecycleService proposalLifecycleService;
    private CrmCaseRepository crmCaseRepository;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setProposalLifecycleService(@Lazy ProposalLifecycleService proposalLifecycleService) {
        this.proposalLifecycleService = proposalLifecycleService;
    }

    @Autowired(required = false)
    public void setCrmCaseRepository(CrmCaseRepository crmCaseRepository) {
        this.crmCaseRepository = crmCaseRepository;
    }

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    private record ActorContext(
            boolean adminMode,
            LifecycleActorType actorType,
            EmployeeAccount employee,
            UserAccount user,
            UserProfile actorProfile,
            RelationshipFamilySide customerSide,
            String displayName
    ) {
    }

    // -------------------------------------------------------------------------
    // Read APIs
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public AdminRelationshipMilestoneResponse getAdminView(UUID proposalId) {
        Proposal proposal = loadProposalForAdminView(proposalId);
        return buildAdminResponse(proposal);
    }

    @Transactional(readOnly = true)
    public CustomerRelationshipMilestoneResponse getCustomerView(UUID requestOrProposalId) {
        ActorContext ctx = resolveCustomerContext(requestOrProposalId);
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, ctx.user().getId());
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional(readOnly = true)
    public Map<UUID, RelationshipMilestoneState> getStateMapByProposalIds(Collection<UUID> proposalIds) {
        if (proposalIds == null || proposalIds.isEmpty()) {
            return Map.of();
        }
        return stateRepository.findByProposalIdIn(proposalIds).stream()
                .collect(Collectors.toMap(
                        s -> s.getProposal().getId(),
                        Function.identity(),
                        (a, b) -> a
                ));
    }

    @Transactional(readOnly = true)
    public RelationshipStageResolver.ResolvedStage resolveSummaryStage(
            Proposal proposal,
            RelationshipMilestoneState state,
            boolean consentWithdrawn,
            boolean blocked,
            RelationshipFamilySide viewerSide
    ) {
        RelationshipMeeting activeMeeting = state != null ? state.getActiveMeeting() : null;
        return stageResolver.resolve(proposal, state, activeMeeting, consentWithdrawn, blocked, viewerSide);
    }

    // -------------------------------------------------------------------------
    // Discussion APIs
    // -------------------------------------------------------------------------

    @Transactional
    public AdminRelationshipMilestoneResponse updateDiscussionByAdmin(UUID proposalId, UpdateDiscussionRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyDiscussionUpdate(proposal, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse updateDiscussionByCustomer(UUID requestOrProposalId, UpdateDiscussionRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        request.setInternalCrmNotes(null);
        applyDiscussionUpdate(proposal, ctx, request);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    private void applyDiscussionUpdate(Proposal proposal, ActorContext ctx, UpdateDiscussionRequest request) {
        if (isIdempotentReplay(proposal.getId(), request.getIdempotencyKey())) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertMeetingEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        String previous = state.getDiscussionState().name();
        Instant now = Instant.now();
        if (state.getDiscussionStartedAt() == null && request.getDiscussionState() != DiscussionState.NOT_STARTED) {
            state.setDiscussionStartedAt(now);
        }
        state.setDiscussionState(request.getDiscussionState());
        state.setDiscussionUpdatedAt(now);
        stateRepository.save(state);

        String customerNote = trimToNull(request.getNotes());
        String crmNote = ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null;

        appendEvent(
                proposal,
                null,
                MilestoneCategory.DISCUSSION,
                MilestoneEventType.DISCUSSION_UPDATED,
                ctx,
                previous,
                request.getDiscussionState().name(),
                now,
                "Asia/Kolkata",
                customerNote,
                crmNote,
                null,
                trimToNull(request.getIdempotencyKey())
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.DISCUSSION_STARTED,
                "Family discussion updated",
                "Discussion state updated to " + request.getDiscussionState().name(),
                ctx
        );
    }

    // -------------------------------------------------------------------------
    // Family Meeting APIs
    // -------------------------------------------------------------------------

    @Transactional
    public AdminRelationshipMilestoneResponse proposeMeetingByAdmin(UUID proposalId, ProposeMeetingRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyProposeMeeting(proposal, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse proposeMeetingByCustomer(UUID requestOrProposalId, ProposeMeetingRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        request.setInternalCrmNotes(null);
        request.setSyncFollowUp(false);
        applyProposeMeeting(proposal, ctx, request);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse confirmMeetingByAdmin(UUID proposalId, UUID meetingId, ConfirmMilestoneSideRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        if (request.getFamilySide() == null) {
            throw new IllegalArgumentException("familySide (FROM_FAMILY or TO_FAMILY) is required for CRM confirmation");
        }
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyConfirmMeeting(proposal, meetingId, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse confirmMeetingByCustomer(UUID requestOrProposalId, UUID meetingId, ConfirmMilestoneSideRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        ConfirmMilestoneSideRequest safeRequest = request != null ? request : new ConfirmMilestoneSideRequest();
        if (safeRequest.getFamilySide() != null && safeRequest.getFamilySide() != ctx.customerSide()) {
            throw new AccessDeniedException("You cannot confirm a family meeting on behalf of the other family.");
        }
        safeRequest.setFamilySide(ctx.customerSide());
        safeRequest.setInternalCrmNotes(null);
        applyConfirmMeeting(proposal, meetingId, ctx, safeRequest);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse rescheduleMeetingByAdmin(UUID proposalId, UUID meetingId, RescheduleMeetingRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyRescheduleMeeting(proposal, meetingId, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse rescheduleMeetingByCustomer(UUID requestOrProposalId, UUID meetingId, RescheduleMeetingRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        request.setInternalCrmNotes(null);
        request.setSyncFollowUp(false);
        applyRescheduleMeeting(proposal, meetingId, ctx, request);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse completeMeetingByAdmin(UUID proposalId, UUID meetingId, CompleteMeetingRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyCompleteMeeting(proposal, meetingId, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse completeMeetingByCustomer(UUID requestOrProposalId, UUID meetingId, CompleteMeetingRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        request.setInternalCrmNotes(null);
        applyCompleteMeeting(proposal, meetingId, ctx, request);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse cancelMeetingByAdmin(UUID proposalId, UUID meetingId, CancelMilestoneRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyCancelMeeting(proposal, meetingId, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse cancelMeetingByCustomer(UUID requestOrProposalId, UUID meetingId, CancelMilestoneRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        CancelMilestoneRequest safeRequest = request != null ? request : new CancelMilestoneRequest();
        safeRequest.setInternalCrmNotes(null);
        applyCancelMeeting(proposal, meetingId, ctx, safeRequest);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    private void applyProposeMeeting(Proposal proposal, ActorContext ctx, ProposeMeetingRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertMeetingEligible(proposal);

        List<RelationshipMeeting> openMeetings = meetingRepository.findByProposalIdAndStatusIn(proposal.getId(), OPEN_MEETING_STATUSES);
        if (!openMeetings.isEmpty()) {
            throw new LifecycleConflictException(
                    "ACTIVE_MEETING_EXISTS",
                    "An active meeting (" + openMeetings.get(0).getBusinessId() + ") already exists. Reschedule, complete, or cancel it first."
            );
        }

        RelationshipMilestoneState state = getOrCreateState(proposal);
        Instant now = Instant.now();
        String timezone = normalizeTimezone(request.getTimezone());
        int nextRound = meetingRepository.findMaxRoundNumberByProposalId(proposal.getId()) + 1;

        RelationshipMeeting meeting = new RelationshipMeeting();
        meeting.setProposal(proposal);
        meeting.setRoundNumber(nextRound);
        meeting.setMeetingType(request.getMeetingType());
        meeting.setStatus(MeetingStatus.PROPOSED);
        meeting.setScheduledAt(request.getScheduledAt());
        meeting.setTimezone(timezone);
        meeting.setLocationOrInstructions(trimToNull(request.getLocationOrInstructions()));
        meeting.setProposedByActorType(ctx.actorType());
        meeting.setProposedByEmployee(ctx.employee());
        meeting.setProposedByUser(ctx.user());
        meeting.setProposedByProfile(ctx.actorProfile());
        meeting.setCustomerSummaryNotes(trimToNull(request.getNotes()));
        meeting.setCrmCoordinationNotes(ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null);
        meeting = meetingRepository.saveAndFlush(meeting);

        FamilyConsentAuthorization primaryAuth = applyInitialMeetingConfirmations(
                proposal, meeting, ctx,
                request.getConfirmForProposingSide(),
                request.getConfirmFromFamily(),
                request.getConfirmToFamily(),
                request.getGuardianConfirmed(),
                request.getGuardianName(),
                request.getGuardianRelation(),
                request.getFromAuthorizationSource(),
                request.getFromEvidenceReference(),
                request.getToAuthorizationSource(),
                request.getToEvidenceReference(),
                idemKey
        );

        meeting = meetingRepository.saveAndFlush(meeting);
        updateStateAfterMeetingChange(state, meeting, now);

        if (ctx.adminMode() && request.isSyncFollowUp() && proposal.getCrmCase() != null) {
            createFollowUpForMeeting(proposal, ctx.employee(), meeting);
        }

        appendEvent(
                proposal,
                meeting,
                MilestoneCategory.MEETING,
                meeting.getStatus() == MeetingStatus.SCHEDULED
                        ? MilestoneEventType.MEETING_SCHEDULED
                        : MilestoneEventType.MEETING_PROPOSED,
                ctx,
                null,
                meeting.getStatus().name(),
                meeting.getScheduledAt(),
                timezone,
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                primaryAuth,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                meeting.getStatus() == MeetingStatus.SCHEDULED
                        ? CrmTimelineEventType.FAMILY_MEETING_SCHEDULED
                        : CrmTimelineEventType.FAMILY_MEETING_PROPOSED,
                "Family meeting Round " + nextRound + " " + meeting.getStatus().name().toLowerCase(),
                "Meeting " + meeting.getBusinessId() + " (" + meeting.getMeetingType() + ") scheduled for " + meeting.getScheduledAt(),
                ctx
        );
    }

    private void applyConfirmMeeting(Proposal proposal, UUID meetingId, ActorContext ctx, ConfirmMilestoneSideRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertMeetingEligible(proposal);

        RelationshipMeeting meeting = loadMeeting(proposal.getId(), meetingId);
        assertConfirmationDate(request, meeting.getScheduledAt());
        if (meeting.getStatus() == MeetingStatus.COMPLETED || meeting.getStatus() == MeetingStatus.CANCELLED
                || meeting.getStatus() == MeetingStatus.POSTPONED) {
            throw new LifecycleConflictException(
                    "INVALID_MEETING_STATE",
                    "Meeting " + meeting.getBusinessId() + " is in " + meeting.getStatus() + " status and cannot be confirmed."
            );
        }

        RelationshipFamilySide side = request.getFamilySide();
        boolean alreadyConfirmed = side == RelationshipFamilySide.FROM_FAMILY
                ? meeting.isFromConfirmed()
                : meeting.isToConfirmed();
        if (alreadyConfirmed) {
            throw new LifecycleConflictException(
                    "ALREADY_CONFIRMED",
                    side.name() + " has already confirmed meeting " + meeting.getBusinessId() + "."
            );
        }

        String previousStatus = meeting.getStatus().name();
        FamilyConsentAuthorization auth = recordSideConsent(
                proposal,
                side,
                AuthorizedActionType.CONFIRM_FAMILY_MEETING,
                ctx,
                Boolean.TRUE.equals(request.getGuardianConfirmed()) || Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                request.getGuardianName(),
                request.getGuardianRelation(),
                request.getAuthorizationSource(),
                request.getEvidenceReference(),
                "Confirm family meeting " + meeting.getBusinessId() + " round " + meeting.getRoundNumber(),
                idemKey != null ? idemKey + ":" + side.name() : null
        );

        Instant now = Instant.now();
        LifecycleActorType effectiveActorType = auth.getActorType() != null ? auth.getActorType() : ctx.actorType();
        if (side == RelationshipFamilySide.FROM_FAMILY) {
            meeting.setFromConfirmed(true);
            meeting.setFromConfirmedAt(now);
            meeting.setFromConfirmedActorType(effectiveActorType);
            meeting.setFromAuthorization(auth);
        } else {
            meeting.setToConfirmed(true);
            meeting.setToConfirmedAt(now);
            meeting.setToConfirmedActorType(effectiveActorType);
            meeting.setToAuthorization(auth);
        }

        if (meeting.isFromConfirmed() && meeting.isToConfirmed()) {
            meeting.setStatus(MeetingStatus.SCHEDULED);
        } else {
            meeting.setStatus(MeetingStatus.AWAITING_CONFIRMATION);
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            meeting.setCrmCoordinationNotes(appendLine(meeting.getCrmCoordinationNotes(), request.getInternalCrmNotes()));
        }

        meeting = meetingRepository.saveAndFlush(meeting);
        RelationshipMilestoneState state = getOrCreateState(proposal);
        updateStateAfterMeetingChange(state, meeting, now);

        MilestoneEventType eventType = meeting.getStatus() == MeetingStatus.SCHEDULED
                ? MilestoneEventType.MEETING_SCHEDULED
                : MilestoneEventType.MEETING_CONFIRMED_BY_SIDE;

        appendEvent(
                proposal,
                meeting,
                MilestoneCategory.MEETING,
                eventType,
                ctx,
                previousStatus,
                meeting.getStatus().name(),
                meeting.getScheduledAt(),
                meeting.getTimezone(),
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                auth,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                meeting.getStatus() == MeetingStatus.SCHEDULED
                        ? CrmTimelineEventType.FAMILY_MEETING_SCHEDULED
                        : CrmTimelineEventType.FAMILY_MEETING_CONFIRMED,
                meeting.getStatus() == MeetingStatus.SCHEDULED
                        ? "Family meeting Round " + meeting.getRoundNumber() + " scheduled (both families confirmed)"
                        : "Family meeting Round " + meeting.getRoundNumber() + " confirmed by " + side.name(),
                "Meeting " + meeting.getBusinessId() + " is now " + meeting.getStatus().name(),
                ctx
        );
    }

    private void applyRescheduleMeeting(Proposal proposal, UUID meetingId, ActorContext ctx, RescheduleMeetingRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertMeetingEligible(proposal);

        RelationshipMeeting previous = loadMeeting(proposal.getId(), meetingId);
        if (previous.getStatus() == MeetingStatus.COMPLETED || previous.getStatus() == MeetingStatus.CANCELLED
                || previous.getStatus() == MeetingStatus.POSTPONED) {
            throw new LifecycleConflictException(
                    "INVALID_MEETING_STATE",
                    "Meeting " + previous.getBusinessId() + " cannot be rescheduled from status " + previous.getStatus() + "."
            );
        }

        String oldStatus = previous.getStatus().name();
        previous.setStatus(MeetingStatus.POSTPONED);
        previous.setCancelReason("Rescheduled to new date/time");
        meetingRepository.saveAndFlush(previous);

        Instant now = Instant.now();
        String timezone = request.getTimezone() != null && !request.getTimezone().isBlank()
                ? request.getTimezone().trim()
                : previous.getTimezone();
        int nextRound = meetingRepository.findMaxRoundNumberByProposalId(proposal.getId()) + 1;

        RelationshipMeeting nextMeeting = new RelationshipMeeting();
        nextMeeting.setProposal(proposal);
        nextMeeting.setRoundNumber(nextRound);
        nextMeeting.setMeetingType(request.getMeetingType() != null ? request.getMeetingType() : previous.getMeetingType());
        nextMeeting.setStatus(MeetingStatus.PROPOSED);
        nextMeeting.setScheduledAt(request.getScheduledAt());
        nextMeeting.setTimezone(timezone);
        nextMeeting.setLocationOrInstructions(
                trimToNull(request.getLocationOrInstructions()) != null
                        ? trimToNull(request.getLocationOrInstructions())
                        : previous.getLocationOrInstructions()
        );
        nextMeeting.setProposedByActorType(ctx.actorType());
        nextMeeting.setProposedByEmployee(ctx.employee());
        nextMeeting.setProposedByUser(ctx.user());
        nextMeeting.setProposedByProfile(ctx.actorProfile());
        nextMeeting.setCustomerSummaryNotes(trimToNull(request.getNotes()));
        nextMeeting.setCrmCoordinationNotes(ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null);
        nextMeeting.setRescheduledFromMeetingId(previous.getId());
        // Fresh confirmations only — stale prior confirmations are NEVER carried over to rescheduled slot.
        nextMeeting.setFromConfirmed(false);
        nextMeeting.setToConfirmed(false);
        nextMeeting = meetingRepository.saveAndFlush(nextMeeting);

        FamilyConsentAuthorization primaryAuth = applyInitialMeetingConfirmations(
                proposal, nextMeeting, ctx,
                request.getConfirmForProposingSide(),
                request.getConfirmFromFamily(),
                request.getConfirmToFamily(),
                request.getGuardianConfirmed(),
                request.getGuardianName(),
                request.getGuardianRelation(),
                request.getFromAuthorizationSource(),
                request.getFromEvidenceReference(),
                request.getToAuthorizationSource(),
                request.getToEvidenceReference(),
                idemKey
        );

        nextMeeting = meetingRepository.saveAndFlush(nextMeeting);
        RelationshipMilestoneState state = getOrCreateState(proposal);
        updateStateAfterMeetingChange(state, nextMeeting, now);

        if (ctx.adminMode() && request.isSyncFollowUp() && proposal.getCrmCase() != null) {
            createFollowUpForMeeting(proposal, ctx.employee(), nextMeeting);
        }

        appendEvent(
                proposal,
                nextMeeting,
                MilestoneCategory.MEETING,
                MilestoneEventType.MEETING_RESCHEDULED,
                ctx,
                oldStatus,
                nextMeeting.getStatus().name(),
                nextMeeting.getScheduledAt(),
                timezone,
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                primaryAuth,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.FAMILY_MEETING_RESCHEDULED,
                "Family meeting rescheduled to Round " + nextRound,
                "Previous meeting " + previous.getBusinessId() + " postponed; new meeting " + nextMeeting.getBusinessId()
                        + " requires fresh confirmation (" + nextMeeting.getStatus().name() + ").",
                ctx
        );
    }

    private void applyCompleteMeeting(Proposal proposal, UUID meetingId, ActorContext ctx, CompleteMeetingRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertMeetingEligible(proposal);

        RelationshipMeeting meeting = loadMeeting(proposal.getId(), meetingId);
        if (meeting.getStatus() != MeetingStatus.SCHEDULED) {
            throw new LifecycleConflictException(
                    "MEETING_NOT_SCHEDULED",
                    "Only a SCHEDULED meeting confirmed by both families can be marked completed. Current status: " + meeting.getStatus()
            );
        }

        String oldStatus = meeting.getStatus().name();
        Instant now = Instant.now();
        meeting.setStatus(MeetingStatus.COMPLETED);
        meeting.setOutcome(request.getOutcome());
        meeting.setOutcomeNotes(trimToNull(request.getOutcomeNotes()));
        meeting.setCompletedAt(now);
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            meeting.setCrmCoordinationNotes(appendLine(meeting.getCrmCoordinationNotes(), request.getInternalCrmNotes()));
        }
        meeting = meetingRepository.saveAndFlush(meeting);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        updateStateAfterMeetingChange(state, meeting, now);

        // NOTE: Meeting completion NEVER auto-confirms engagement or closes the CRM case.
        appendEvent(
                proposal,
                meeting,
                MilestoneCategory.MEETING,
                MilestoneEventType.MEETING_COMPLETED,
                ctx,
                oldStatus,
                MeetingStatus.COMPLETED.name(),
                now,
                meeting.getTimezone(),
                trimToNull(request.getOutcomeNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                null,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.FAMILY_MEETING_COMPLETED,
                "Family meeting Round " + meeting.getRoundNumber() + " completed (" + request.getOutcome() + ")",
                "Meeting " + meeting.getBusinessId() + " completed with outcome " + request.getOutcome() + ". Next step awaits explicit family decision.",
                ctx
        );
    }

    private void applyCancelMeeting(Proposal proposal, UUID meetingId, ActorContext ctx, CancelMilestoneRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);

        RelationshipMeeting meeting = loadMeeting(proposal.getId(), meetingId);
        if (meeting.getStatus() == MeetingStatus.COMPLETED || meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new LifecycleConflictException(
                    "INVALID_MEETING_STATE",
                    "Meeting " + meeting.getBusinessId() + " is already " + meeting.getStatus() + "."
            );
        }

        String oldStatus = meeting.getStatus().name();
        Instant now = Instant.now();
        meeting.setStatus(MeetingStatus.CANCELLED);
        meeting.setCancelReason(trimToNull(request.getReason()));
        meeting.setCancelledAt(now);
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            meeting.setCrmCoordinationNotes(appendLine(meeting.getCrmCoordinationNotes(), request.getInternalCrmNotes()));
        }
        meeting = meetingRepository.saveAndFlush(meeting);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        updateStateAfterMeetingChange(state, meeting, now);

        // NOTE: Cancelling a meeting NEVER cancels the underlying formal Proposal.
        appendEvent(
                proposal,
                meeting,
                MilestoneCategory.MEETING,
                MilestoneEventType.MEETING_CANCELLED,
                ctx,
                oldStatus,
                MeetingStatus.CANCELLED.name(),
                now,
                meeting.getTimezone(),
                trimToNull(request.getReason()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                null,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.FAMILY_MEETING_CANCELLED,
                "Family meeting Round " + meeting.getRoundNumber() + " cancelled",
                "Meeting " + meeting.getBusinessId() + " cancelled. Formal proposal remains intact.",
                ctx
        );
    }

    // -------------------------------------------------------------------------
    // Engagement APIs
    // -------------------------------------------------------------------------

    @Transactional
    public AdminRelationshipMilestoneResponse startEngagementDiscussionByAdmin(UUID proposalId, StartEngagementDiscussionRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        StartEngagementDiscussionRequest safe = request != null ? request : new StartEngagementDiscussionRequest();
        applyStartEngagementDiscussion(proposal, ctx, safe);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse startEngagementDiscussionByCustomer(UUID requestOrProposalId, StartEngagementDiscussionRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        StartEngagementDiscussionRequest safe = request != null ? request : new StartEngagementDiscussionRequest();
        safe.setInternalCrmNotes(null);
        applyStartEngagementDiscussion(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse proposeEngagementByAdmin(UUID proposalId, ProposeEngagementRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyProposeEngagement(proposal, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse proposeEngagementByCustomer(UUID requestOrProposalId, ProposeEngagementRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        request.setInternalCrmNotes(null);
        applyProposeEngagement(proposal, ctx, request);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse confirmEngagementByAdmin(UUID proposalId, ConfirmMilestoneSideRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        if (request.getFamilySide() == null) {
            throw new IllegalArgumentException("familySide (FROM_FAMILY or TO_FAMILY) is required for CRM confirmation");
        }
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyConfirmEngagement(proposal, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse confirmEngagementByCustomer(UUID requestOrProposalId, ConfirmMilestoneSideRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        ConfirmMilestoneSideRequest safeRequest = request != null ? request : new ConfirmMilestoneSideRequest();
        if (safeRequest.getFamilySide() != null && safeRequest.getFamilySide() != ctx.customerSide()) {
            throw new AccessDeniedException("You cannot confirm engagement on behalf of the other family.");
        }
        safeRequest.setFamilySide(ctx.customerSide());
        safeRequest.setInternalCrmNotes(null);
        applyConfirmEngagement(proposal, ctx, safeRequest);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse postponeEngagementByAdmin(UUID proposalId, PostponeEngagementRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyPostponeEngagement(proposal, ctx, request != null ? request : new PostponeEngagementRequest());
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse postponeEngagementByCustomer(UUID requestOrProposalId, PostponeEngagementRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        PostponeEngagementRequest safe = request != null ? request : new PostponeEngagementRequest();
        safe.setInternalCrmNotes(null);
        applyPostponeEngagement(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse completeEngagementByAdmin(UUID proposalId, CompleteEngagementRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyCompleteEngagement(proposal, ctx, request != null ? request : new CompleteEngagementRequest());
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse completeEngagementByCustomer(UUID requestOrProposalId, CompleteEngagementRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        CompleteEngagementRequest safe = request != null ? request : new CompleteEngagementRequest();
        safe.setInternalCrmNotes(null);
        applyCompleteEngagement(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse cancelEngagementByAdmin(UUID proposalId, CancelMilestoneRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyCancelEngagement(proposal, ctx, request != null ? request : new CancelMilestoneRequest());
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse cancelEngagementByCustomer(UUID requestOrProposalId, CancelMilestoneRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        CancelMilestoneRequest safe = request != null ? request : new CancelMilestoneRequest();
        safe.setInternalCrmNotes(null);
        applyCancelEngagement(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    private void applyStartEngagementDiscussion(Proposal proposal, ActorContext ctx, StartEngagementDiscussionRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertEngagementEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getEngagementState() == EngagementState.ENGAGEMENT_DATE_FIXED
                || state.getEngagementState() == EngagementState.ENGAGEMENT_COMPLETED) {
            throw new LifecycleConflictException(
                    "INVALID_ENGAGEMENT_STATE",
                    "Engagement is already " + state.getEngagementState() + "."
            );
        }

        String previous = state.getEngagementState().name();
        state.setEngagementState(EngagementState.ENGAGEMENT_BEING_DISCUSSED);
        if (trimToNull(request.getNotes()) != null) {
            state.setEngagementNotes(trimToNull(request.getNotes()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setEngagementCrmNotes(appendLine(state.getEngagementCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        appendEvent(
                proposal,
                null,
                MilestoneCategory.ENGAGEMENT,
                MilestoneEventType.ENGAGEMENT_DISCUSSION_STARTED,
                ctx,
                previous,
                EngagementState.ENGAGEMENT_BEING_DISCUSSED.name(),
                Instant.now(),
                state.getEngagementTimezone(),
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                null,
                idemKey
        );
    }

    private void applyProposeEngagement(Proposal proposal, ActorContext ctx, ProposeEngagementRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertEngagementEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getEngagementState() == EngagementState.ENGAGEMENT_COMPLETED) {
            throw new LifecycleConflictException(
                    "ENGAGEMENT_ALREADY_COMPLETED",
                    "Completed engagement cannot be modified."
            );
        }

        String previous = state.getEngagementState().name();
        Instant now = Instant.now();
        String timezone = normalizeTimezone(request.getTimezone());

        // CRITICAL INVARIANT: Any new proposed engagement date clears ALL stale prior confirmations.
        resetEngagementConfirmations(state);
        state.setEngagementProposedDate(request.getProposedDate());
        state.setEngagementTimezone(timezone);
        state.setEngagementProposedByActorType(ctx.actorType());
        state.setEngagementProposedByProfile(ctx.actorProfile());
        state.setEngagementCancelReason(null);
        if (trimToNull(request.getNotes()) != null) {
            state.setEngagementNotes(trimToNull(request.getNotes()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setEngagementCrmNotes(appendLine(state.getEngagementCrmNotes(), request.getInternalCrmNotes()));
        }

        FamilyConsentAuthorization primaryAuth = applyInitialEngagementConfirmations(proposal, state, ctx, request, now, idemKey);

        if (state.isEngagementFromConfirmed() && state.isEngagementToConfirmed()) {
            state.setEngagementState(EngagementState.ENGAGEMENT_DATE_FIXED);
            state.setEngagementFixedDate(state.getEngagementProposedDate());
        } else if (state.isEngagementFromConfirmed() || state.isEngagementToConfirmed()) {
            state.setEngagementState(EngagementState.ENGAGEMENT_CONFIRMATION_PENDING);
            state.setEngagementFixedDate(null);
        } else {
            state.setEngagementState(EngagementState.ENGAGEMENT_PROPOSED);
            state.setEngagementFixedDate(null);
        }

        stateRepository.saveAndFlush(state);

        MilestoneEventType eventType = state.getEngagementState() == EngagementState.ENGAGEMENT_DATE_FIXED
                ? MilestoneEventType.ENGAGEMENT_DATE_FIXED
                : MilestoneEventType.ENGAGEMENT_PROPOSED;

        appendEvent(
                proposal,
                null,
                MilestoneCategory.ENGAGEMENT,
                eventType,
                ctx,
                previous,
                state.getEngagementState().name(),
                state.getEngagementProposedDate(),
                timezone,
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                primaryAuth,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                eventType == MilestoneEventType.ENGAGEMENT_DATE_FIXED
                        ? CrmTimelineEventType.ENGAGEMENT_DATE_FIXED
                        : CrmTimelineEventType.ENGAGEMENT_PROPOSED,
                eventType == MilestoneEventType.ENGAGEMENT_DATE_FIXED
                        ? "Engagement date fixed (both families confirmed)"
                        : "Engagement date proposed",
                "Proposed engagement date: " + state.getEngagementProposedDate() + " (" + state.getEngagementState() + ")",
                ctx
        );
    }

    private void applyConfirmEngagement(Proposal proposal, ActorContext ctx, ConfirmMilestoneSideRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertEngagementEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        assertConfirmationDate(request, state.getEngagementProposedDate());
        if (state.getEngagementProposedDate() == null
                || (state.getEngagementState() != EngagementState.ENGAGEMENT_PROPOSED
                && state.getEngagementState() != EngagementState.ENGAGEMENT_CONFIRMATION_PENDING)) {
            throw new LifecycleConflictException(
                    "NO_PENDING_ENGAGEMENT_DATE",
                    "An active proposed engagement date is required before confirmation. Current state: " + state.getEngagementState()
            );
        }

        RelationshipFamilySide side = request.getFamilySide();
        boolean alreadyConfirmed = side == RelationshipFamilySide.FROM_FAMILY
                ? state.isEngagementFromConfirmed()
                : state.isEngagementToConfirmed();
        if (alreadyConfirmed) {
            throw new LifecycleConflictException(
                    "ALREADY_CONFIRMED",
                    side.name() + " has already confirmed the proposed engagement date."
            );
        }

        String previous = state.getEngagementState().name();
        FamilyConsentAuthorization auth = recordSideConsent(
                proposal,
                side,
                AuthorizedActionType.CONFIRM_ENGAGEMENT_DATE,
                ctx,
                Boolean.TRUE.equals(request.getGuardianConfirmed()) || Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                request.getGuardianName(),
                request.getGuardianRelation(),
                request.getAuthorizationSource(),
                request.getEvidenceReference(),
                "Confirm engagement date " + state.getEngagementProposedDate(),
                idemKey != null ? idemKey + ":" + side.name() : null
        );

        Instant now = Instant.now();
        LifecycleActorType effectiveActorType = auth.getActorType() != null ? auth.getActorType() : ctx.actorType();
        if (side == RelationshipFamilySide.FROM_FAMILY) {
            state.setEngagementFromConfirmed(true);
            state.setEngagementFromConfirmedAt(now);
            state.setEngagementFromActorType(effectiveActorType);
            state.setEngagementFromAuthorization(auth);
        } else {
            state.setEngagementToConfirmed(true);
            state.setEngagementToConfirmedAt(now);
            state.setEngagementToActorType(effectiveActorType);
            state.setEngagementToAuthorization(auth);
        }

        boolean bothConfirmed = state.isEngagementFromConfirmed() && state.isEngagementToConfirmed();
        if (bothConfirmed) {
            state.setEngagementState(EngagementState.ENGAGEMENT_DATE_FIXED);
            state.setEngagementFixedDate(state.getEngagementProposedDate());
        } else {
            state.setEngagementState(EngagementState.ENGAGEMENT_CONFIRMATION_PENDING);
            state.setEngagementFixedDate(null);
        }

        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setEngagementCrmNotes(appendLine(state.getEngagementCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        MilestoneEventType eventType = bothConfirmed
                ? MilestoneEventType.ENGAGEMENT_DATE_FIXED
                : MilestoneEventType.ENGAGEMENT_CONFIRMED_BY_SIDE;

        appendEvent(
                proposal,
                null,
                MilestoneCategory.ENGAGEMENT,
                eventType,
                ctx,
                previous,
                state.getEngagementState().name(),
                bothConfirmed ? state.getEngagementFixedDate() : state.getEngagementProposedDate(),
                state.getEngagementTimezone(),
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                auth,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                bothConfirmed ? CrmTimelineEventType.ENGAGEMENT_DATE_FIXED : CrmTimelineEventType.ENGAGEMENT_CONFIRMED,
                bothConfirmed
                        ? "Engagement date fixed (both families confirmed)"
                        : "Engagement date confirmed by " + side.name(),
                "Engagement date: " + state.getEngagementProposedDate() + ", state: " + state.getEngagementState(),
                ctx
        );
    }

    private void applyPostponeEngagement(Proposal proposal, ActorContext ctx, PostponeEngagementRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertEngagementEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getEngagementState() == EngagementState.NONE
                || state.getEngagementState() == EngagementState.ENGAGEMENT_COMPLETED
                || state.getEngagementState() == EngagementState.ENGAGEMENT_CANCELLED) {
            throw new LifecycleConflictException(
                    "INVALID_ENGAGEMENT_STATE",
                    "Engagement cannot be postponed from state " + state.getEngagementState() + "."
            );
        }

        String previous = state.getEngagementState().name();
        // CRITICAL INVARIANT: Postponing/changing date clears fixed date AND both family confirmations!
        resetEngagementConfirmations(state);

        if (request.getNewProposedDate() != null) {
            state.setEngagementProposedDate(request.getNewProposedDate());
            state.setEngagementState(EngagementState.ENGAGEMENT_PROPOSED);
            if (trimToNull(request.getTimezone()) != null) {
                state.setEngagementTimezone(normalizeTimezone(request.getTimezone()));
            }
        } else {
            state.setEngagementProposedDate(null);
            state.setEngagementState(EngagementState.ENGAGEMENT_POSTPONED);
        }

        if (trimToNull(request.getReason()) != null) {
            state.setEngagementNotes(trimToNull(request.getReason()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setEngagementCrmNotes(appendLine(state.getEngagementCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        appendEvent(
                proposal,
                null,
                MilestoneCategory.ENGAGEMENT,
                MilestoneEventType.ENGAGEMENT_POSTPONED,
                ctx,
                previous,
                state.getEngagementState().name(),
                request.getNewProposedDate(),
                state.getEngagementTimezone(),
                trimToNull(request.getReason()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                null,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.ENGAGEMENT_POSTPONED,
                "Engagement postponed — fresh confirmation required",
                "Engagement moved from " + previous + " to " + state.getEngagementState()
                        + (request.getReason() != null ? ". Reason: " + request.getReason().trim() : ""),
                ctx
        );
    }

    private void applyCompleteEngagement(Proposal proposal, ActorContext ctx, CompleteEngagementRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertEngagementEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getEngagementState() != EngagementState.ENGAGEMENT_DATE_FIXED
                || !state.isEngagementFromConfirmed()
                || !state.isEngagementToConfirmed()) {
            throw new LifecycleConflictException(
                    "ENGAGEMENT_NOT_FIXED",
                    "Engagement can only be marked COMPLETED after ENGAGEMENT_DATE_FIXED is confirmed by both families. Current state: " + state.getEngagementState()
            );
        }

        Instant completedAt = request.getCompletedAt() != null ? request.getCompletedAt() : Instant.now();
        String previous = state.getEngagementState().name();
        state.setEngagementState(EngagementState.ENGAGEMENT_COMPLETED);
        state.setEngagementCompletedAt(completedAt);
        if (trimToNull(request.getNotes()) != null) {
            state.setEngagementNotes(trimToNull(request.getNotes()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setEngagementCrmNotes(appendLine(state.getEngagementCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        // CRITICAL INVARIANT: Engagement COMPLETED never creates Nikah completion and NEVER closes CrmCase!
        appendEvent(
                proposal,
                null,
                MilestoneCategory.ENGAGEMENT,
                MilestoneEventType.ENGAGEMENT_COMPLETED,
                ctx,
                previous,
                EngagementState.ENGAGEMENT_COMPLETED.name(),
                completedAt,
                state.getEngagementTimezone(),
                trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                null,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.ENGAGEMENT_COMPLETED,
                "Engagement completed (CRM case remains active for Nikah stage)",
                "Engagement completed on " + completedAt + ". Nikah milestone remains pending (Phase 4).",
                ctx
        );

        auditLogService.record(
                AuditAction.PIPELINE_STAGE_CHANGED,
                AuditEntityType.PROPOSAL,
                proposal.getId(),
                "Engagement completed for proposal " + proposal.getBusinessId()
        );
    }

    private void applyCancelEngagement(Proposal proposal, ActorContext ctx, CancelMilestoneRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getEngagementState() == EngagementState.NONE
                || state.getEngagementState() == EngagementState.ENGAGEMENT_COMPLETED
                || state.getEngagementState() == EngagementState.ENGAGEMENT_CANCELLED) {
            throw new LifecycleConflictException(
                    "INVALID_ENGAGEMENT_STATE",
                    "Engagement cannot be cancelled from state " + state.getEngagementState() + "."
            );
        }

        String previous = state.getEngagementState().name();
        resetEngagementConfirmations(state);
        state.setEngagementState(EngagementState.ENGAGEMENT_CANCELLED);
        state.setEngagementCancelReason(trimToNull(request.getReason()));
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setEngagementCrmNotes(appendLine(state.getEngagementCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        // CRITICAL INVARIANT: Cancelling engagement NEVER auto-cancels the formal Proposal.
        appendEvent(
                proposal,
                null,
                MilestoneCategory.ENGAGEMENT,
                MilestoneEventType.ENGAGEMENT_CANCELLED,
                ctx,
                previous,
                EngagementState.ENGAGEMENT_CANCELLED.name(),
                Instant.now(),
                state.getEngagementTimezone(),
                trimToNull(request.getReason()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null,
                null,
                idemKey
        );

        appendCrmTimeline(
                proposal,
                CrmTimelineEventType.ENGAGEMENT_CANCELLED,
                "Engagement cancelled",
                "Engagement cancelled (" + (request.getReason() != null ? request.getReason().trim() : "No reason")
                        + "). Formal proposal remains active unless explicitly cancelled.",
                ctx
        );
    }

    // -------------------------------------------------------------------------
    // Phase 4: Nikah Lifecycle, Verification, Closure & Outcome Correction
    // -------------------------------------------------------------------------

    @Transactional
    public AdminRelationshipMilestoneResponse startNikahDiscussionByAdmin(UUID proposalId, StartNikahDiscussionRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        StartNikahDiscussionRequest safe = request != null ? request : new StartNikahDiscussionRequest();
        applyStartNikahDiscussion(proposal, ctx, safe);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse startNikahDiscussionByCustomer(UUID requestOrProposalId, StartNikahDiscussionRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        StartNikahDiscussionRequest safe = request != null ? request : new StartNikahDiscussionRequest();
        safe.setInternalCrmNotes(null);
        applyStartNikahDiscussion(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse proposeNikahByAdmin(UUID proposalId, ProposeNikahRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyProposeNikah(proposal, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse proposeNikahByCustomer(UUID requestOrProposalId, ProposeNikahRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        request.setInternalCrmNotes(null);
        applyProposeNikah(proposal, ctx, request);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse confirmNikahByAdmin(UUID proposalId, ConfirmMilestoneSideRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        if (request.getFamilySide() == null) {
            throw new IllegalArgumentException("familySide (FROM_FAMILY or TO_FAMILY) is required for CRM confirmation");
        }
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyConfirmNikah(proposal, ctx, request);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse confirmNikahByCustomer(UUID requestOrProposalId, ConfirmMilestoneSideRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        ConfirmMilestoneSideRequest safeRequest = request != null ? request : new ConfirmMilestoneSideRequest();
        if (safeRequest.getFamilySide() != null && safeRequest.getFamilySide() != ctx.customerSide()) {
            throw new AccessDeniedException("You cannot confirm Nikah date on behalf of the other family.");
        }
        safeRequest.setFamilySide(ctx.customerSide());
        safeRequest.setInternalCrmNotes(null);
        applyConfirmNikah(proposal, ctx, safeRequest);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse postponeNikahByAdmin(UUID proposalId, PostponeNikahRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyPostponeNikah(proposal, ctx, request != null ? request : new PostponeNikahRequest());
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse postponeNikahByCustomer(UUID requestOrProposalId, PostponeNikahRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        PostponeNikahRequest safe = request != null ? request : new PostponeNikahRequest();
        safe.setInternalCrmNotes(null);
        applyPostponeNikah(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse cancelNikahByAdmin(UUID proposalId, CancelMilestoneRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyCancelNikah(proposal, ctx, request != null ? request : new CancelMilestoneRequest());
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse cancelNikahByCustomer(UUID requestOrProposalId, CancelMilestoneRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        CancelMilestoneRequest safe = request != null ? request : new CancelMilestoneRequest();
        safe.setInternalCrmNotes(null);
        applyCancelNikah(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse reportNikahCompletionByAdmin(UUID proposalId, ReportNikahCompletionRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ReportNikahCompletionRequest safe = request != null ? request : new ReportNikahCompletionRequest();
        if (safe.getFamilySide() == null) {
            throw new IllegalArgumentException("familySide (FROM_FAMILY or TO_FAMILY) is required when CRM reports Nikah completion");
        }
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyReportNikahCompletion(proposal, ctx, safe);
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse reportNikahCompletionByCustomer(UUID requestOrProposalId, ReportNikahCompletionRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        ReportNikahCompletionRequest safe = request != null ? request : new ReportNikahCompletionRequest();
        if (safe.getFamilySide() != null && safe.getFamilySide() != ctx.customerSide()) {
            throw new AccessDeniedException("You cannot report Nikah completion on behalf of the other family.");
        }
        safe.setFamilySide(ctx.customerSide());
        safe.setInternalCrmNotes(null);
        applyReportNikahCompletion(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse verifyNikahCompletionByAdmin(UUID proposalId, VerifyNikahCompletionRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return buildAdminResponse(proposal);
        }
        assertActiveSafetyAndConsent(proposal);
        assertNikahEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getNikahState() != NikahState.NIKAH_VERIFICATION_PENDING) {
            throw new LifecycleConflictException(
                    "NIKAH_NOT_PENDING_VERIFICATION",
                    "Nikah completion must be reported and pending review before verification. Current state: " + state.getNikahState()
            );
        }

        String previous = state.getNikahState().name();
        Instant now = Instant.now();

        if (!Boolean.TRUE.equals(request.getApproved())) {
            state.setNikahVerificationStatus(NikahVerificationStatus.REJECTED);
            state.setNikahState(NikahState.NIKAH_DATE_FIXED);
            state.setNikahCompletionFromConfirmed(false);
            state.setNikahCompletionToConfirmed(false);
            state.setNikahVerifiedAt(now);
            state.setNikahVerifiedByEmployee(employee);
            state.setNikahVerificationMethod(trimToNull(request.getVerificationMethod()));
            state.setNikahVerificationReference(trimToNull(request.getVerificationReference()));
            state.setNikahVerificationNotes(trimToNull(request.getNotes()));
            if (trimToNull(request.getInternalCrmNotes()) != null) {
                state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
            }
            stateRepository.saveAndFlush(state);

            appendEvent(
                    proposal, null, MilestoneCategory.NIKAH, MilestoneEventType.NIKAH_VERIFICATION_REVIEWED,
                    ctx, previous, state.getNikahState().name(), now, state.getNikahTimezone(),
                    trimToNull(request.getNotes()) != null ? trimToNull(request.getNotes()) : "Verification rejected; returned to NIKAH_DATE_FIXED",
                    trimToNull(request.getInternalCrmNotes()), null, idemKey
            );
            appendCrmTimeline(proposal, CrmTimelineEventType.NIKAH_VERIFIED,
                    "Nikah completion verification rejected", "Returned to NIKAH_DATE_FIXED for accurate reporting.", ctx);
            return buildAdminResponse(proposal);
        }

        String rawVerRef = trimToNull(request.getVerificationReference());
        if (rawVerRef == null) {
            throw new LifecycleConflictException(
                    "MISSING_VERIFICATION_REFERENCE",
                    "Verification reference (e.g. ceremony confirmation or Imam/Qazi attestation ref) is mandatory."
            );
        }
        String verRef = familyConsentService != null
                ? familyConsentService.validateStructuredEvidenceReference(rawVerRef)
                : rawVerRef;
        boolean bothReported = state.isNikahCompletionFromConfirmed() && state.isNikahCompletionToConfirmed();
        String rawCounterpartyRef = trimToNull(request.getCounterpartyConfirmationEvidenceRef());
        if (!bothReported && rawCounterpartyRef == null) {
            throw new LifecycleConflictException(
                    "OPPOSITE_FAMILY_CONFIRMATION_REQUIRED",
                    "Nikah completion cannot be verified from a single family's claim alone. Require second-family confirmation or counterparty attestation reference."
            );
        }
        String counterpartyRef = rawCounterpartyRef != null && familyConsentService != null
                ? familyConsentService.validateStructuredEvidenceReference(rawCounterpartyRef)
                : rawCounterpartyRef;

        state.setNikahVerificationStatus(NikahVerificationStatus.VERIFIED);
        state.setNikahState(NikahState.NIKAH_COMPLETED_VERIFIED);
        state.setNikahVerifiedAt(now);
        state.setNikahVerifiedByEmployee(employee);
        state.setNikahVerificationMethod(trimToNull(request.getVerificationMethod()) != null
                ? trimToNull(request.getVerificationMethod())
                : (bothReported ? "BILATERAL_FAMILY_CONFIRMATION" : "CRM_BILATERAL_ATTESTATION"));
        state.setNikahVerificationReference(counterpartyRef != null ? verRef + " | Partner:" + counterpartyRef : verRef);
        state.setNikahVerificationNotes(trimToNull(request.getNotes()));
        if (trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        appendEvent(
                proposal, null, MilestoneCategory.NIKAH, MilestoneEventType.NIKAH_COMPLETED_VERIFIED,
                ctx, previous, NikahState.NIKAH_COMPLETED_VERIFIED.name(), now, state.getNikahTimezone(),
                trimToNull(request.getNotes()), trimToNull(request.getInternalCrmNotes()), null, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.NIKAH_VERIFIED,
                "Nikah completion verified", "Nikah milestone verified under Qabiltu policy (" + state.getNikahVerificationMethod() + ").", ctx);
        auditLogService.record(AuditAction.PIPELINE_STAGE_CHANGED, AuditEntityType.PROPOSAL, proposal.getId(),
                "Nikah verified for proposal " + proposal.getBusinessId());

        return buildAdminResponse(proposal);
    }

    @Transactional
    public AdminRelationshipMilestoneResponse closeRelationshipSuccessByAdmin(UUID proposalId, CloseRelationshipSuccessRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        CloseRelationshipSuccessRequest safe = request != null ? request : new CloseRelationshipSuccessRequest();
        String idemKey = trimToNull(safe.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return buildAdminResponse(proposal);
        }
        assertActiveSafetyAndConsent(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getRelationshipOutcome() != RelationshipOutcome.ACTIVE) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_ALREADY_CLOSED",
                    "Relationship is already closed with outcome " + state.getRelationshipOutcome() + "."
            );
        }
        if (proposal.getStatus() != ProposalStatus.ACCEPTED
                || state.getNikahState() != NikahState.NIKAH_COMPLETED_VERIFIED
                || state.getNikahVerificationStatus() != NikahVerificationStatus.VERIFIED) {
            throw new LifecycleConflictException(
                    "NIKAH_VERIFICATION_REQUIRED",
                    "Successful marriage closure is permitted ONLY after Nikah completion is verified. Current Nikah state: "
                            + state.getNikahState() + " (" + state.getNikahVerificationStatus() + ")"
            );
        }

        Instant now = Instant.now();
        String previous = state.getRelationshipOutcome().name();
        String closureBizId = generateClosureBusinessId();
        state.setRelationshipOutcome(RelationshipOutcome.SUCCESSFULLY_COMPLETED);
        state.setOutcomeBusinessId(closureBizId);
        state.setOutcomeReason(trimToNull(safe.getNotes()) != null ? trimToNull(safe.getNotes()) : "Verified Nikah completed");
        if (trimToNull(safe.getInternalCrmNotes()) != null) {
            state.setOutcomeCrmNotes(appendLine(state.getOutcomeCrmNotes(), safe.getInternalCrmNotes()));
        }
        state.setOutcomeClosedAt(now);
        state.setOutcomeClosedByActorType(LifecycleActorType.EMPLOYEE);
        state.setOutcomeClosedByEmployee(employee);

        boolean closedCrmCase = false;
        CrmCase crmCase = proposal.getCrmCase();
        if (!Boolean.FALSE.equals(safe.getCloseCrmCaseIfEligible())
                && crmCase != null
                && crmCaseRepository != null
                && crmCase.getStatus() != CrmCaseStatus.CLOSED
                && crmCase.getStatus() != CrmCaseStatus.RESOLVED) {
            long otherActiveCount = crmCase.getUserAccount() != null
                    ? proposalRepository.countActiveOtherProposalsForUser(
                            crmCase.getUserAccount().getId(),
                            proposal.getId(),
                            ProposalTransitionPolicy.ACTIVE_STATUSES
                    )
                    : 0L;
            if (otherActiveCount == 0L) {
                crmCase.setStage(CrmCaseStage.CLOSED_SUCCESS);
                crmCase.setStatus(CrmCaseStatus.CLOSED);
                crmCase.setClosedAt(now);
                crmCase.setLastOutcome("Marriage successfully closed (" + closureBizId + ")");
                crmCaseRepository.save(crmCase);
                closedCrmCase = true;
            } else {
                crmCase.setLastOutcome("Relationship " + proposal.getBusinessId() + " closed (" + closureBizId + "); CRM case kept open due to " + otherActiveCount + " other active proposal(s).");
                crmCaseRepository.save(crmCase);
            }
        }
        state.setCrmCaseClosedOnOutcome(closedCrmCase);
        stateRepository.saveAndFlush(state);

        if (profileAvailabilityService != null) {
            profileAvailabilityService.releaseOrFinalizeOnOutcome(
                    proposal,
                    ProfileAvailabilityService.OutcomeLockAction.MAKE_PERMANENT,
                    "Verified Nikah marriage completed (" + closureBizId + ")",
                    LifecycleActorType.EMPLOYEE,
                    employee
            );
        }

        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        appendEvent(
                proposal, null, MilestoneCategory.OUTCOME, MilestoneEventType.RELATIONSHIP_CLOSED_SUCCESS,
                ctx, previous, RelationshipOutcome.SUCCESSFULLY_COMPLETED.name(), now, state.getNikahTimezone(),
                state.getOutcomeReason(), trimToNull(safe.getInternalCrmNotes()), null, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.RELATIONSHIP_CLOSED_SUCCESS,
                "Relationship closed — Marriage Verified (" + closureBizId + ")",
                closedCrmCase
                        ? "Verified marriage closure completed and CRM case marked CLOSED_SUCCESS."
                        : "Verified marriage closure completed. CRM case kept active for remaining family items.",
                ctx);
        auditLogService.record(AuditAction.PIPELINE_ACCEPTED, AuditEntityType.PROPOSAL, proposal.getId(),
                "Verified marriage closure " + closureBizId + " for proposal " + proposal.getBusinessId());

        return buildAdminResponse(proposal);
    }

    @Transactional
    public AdminRelationshipMilestoneResponse closeRelationshipBrokenByAdmin(UUID proposalId, CloseRelationshipBrokenRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        applyCloseBroken(proposal, ctx, request != null ? request : new CloseRelationshipBrokenRequest());
        return buildAdminResponse(proposal);
    }

    @Transactional
    public CustomerRelationshipMilestoneResponse closeRelationshipBrokenByCustomer(UUID requestOrProposalId, CloseRelationshipBrokenRequest request) {
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, currentCustomerId());
        ActorContext ctx = buildCustomerActorContext(proposal);
        CloseRelationshipBrokenRequest safe = request != null ? request : new CloseRelationshipBrokenRequest();
        safe.setInternalCrmNotes(null);
        applyCloseBroken(proposal, ctx, safe);
        return buildCustomerResponse(proposal, ctx.customerSide());
    }

    @Transactional
    public AdminRelationshipMilestoneResponse correctOutcomeByAdmin(UUID proposalId, CorrectOutcomeRequest request) {
        Proposal proposal = loadProposalForAdminUpdate(proposalId);
        EmployeeAccount employee = permissionService.getCurrentEmployee();
        if (!permissionService.isAdmin(employee)) {
            throw new AccessDeniedException("Only ADMIN or SUPER_ADMIN can correct historical relationship outcomes.");
        }
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return buildAdminResponse(proposal);
        }

        RelationshipMilestoneState state = getOrCreateState(proposal);
        String previousOutcome = state.getRelationshipOutcome().name();
        Instant now = Instant.now();

        boolean reopeningCrmCase = state.isCrmCaseClosedOnOutcome()
                && request.getTargetOutcome() == RelationshipOutcome.ACTIVE
                && proposal.getCrmCase() != null
                && crmCaseRepository != null;

        state.setRelationshipOutcome(request.getTargetOutcome());
        if (request.getTargetNikahState() != null) {
            state.setNikahState(request.getTargetNikahState());
            if (request.getTargetNikahState() != NikahState.NIKAH_COMPLETED_VERIFIED) {
                state.setNikahVerificationStatus(
                        request.getTargetNikahState() == NikahState.NIKAH_VERIFICATION_PENDING
                                ? NikahVerificationStatus.PENDING_REVIEW
                                : NikahVerificationStatus.NOT_REPORTED
                );
            }
        }
        if (request.getTargetOutcome() == RelationshipOutcome.ACTIVE) {
            state.setOutcomeBusinessId(null);
            state.setOutcomeClosedAt(null);
            state.setOutcomeReason("Corrected: " + request.getCorrectionReason().trim());
            state.setCrmCaseClosedOnOutcome(false);
        } else {
            state.setOutcomeReason(request.getCorrectionReason().trim());
        }
        if (trimToNull(request.getInternalCrmNotes()) != null) {
            state.setOutcomeCrmNotes(appendLine(state.getOutcomeCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        if (reopeningCrmCase) {
            CrmCase c = proposal.getCrmCase();
            c.setStatus(CrmCaseStatus.IN_PROGRESS);
            c.setStage(CrmCaseStage.FOLLOW_UP);
            c.setClosedAt(null);
            c.setLastOutcome("Reopened after audited outcome correction (" + request.getApprovalReference().trim() + ")");
            crmCaseRepository.save(c);
        }

        ActorContext ctx = new ActorContext(true, LifecycleActorType.EMPLOYEE, employee, null, null, null, employee.getFullName());
        appendEvent(
                proposal, null, MilestoneCategory.OUTCOME, MilestoneEventType.OUTCOME_CORRECTED,
                ctx, previousOutcome, request.getTargetOutcome().name(), now, state.getNikahTimezone(),
                request.getCorrectionReason().trim() + " (Ref: " + request.getApprovalReference().trim() + ")",
                trimToNull(request.getInternalCrmNotes()), null, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.MILESTONE_CORRECTED,
                "Relationship outcome corrected by Admin",
                "Changed from " + previousOutcome + " to " + request.getTargetOutcome() + " (" + request.getApprovalReference().trim() + ")", ctx);
        auditLogService.record(AuditAction.PIPELINE_STAGE_CHANGED, AuditEntityType.PROPOSAL, proposal.getId(),
                "Outcome corrected from " + previousOutcome + " to " + request.getTargetOutcome());

        return buildAdminResponse(proposal);
    }

    private void applyStartNikahDiscussion(Proposal proposal, ActorContext ctx, StartNikahDiscussionRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertNikahEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getNikahState() == NikahState.NIKAH_DATE_FIXED
                || state.getNikahState() == NikahState.NIKAH_VERIFICATION_PENDING
                || state.getNikahState() == NikahState.NIKAH_COMPLETED_VERIFIED) {
            throw new LifecycleConflictException(
                    "INVALID_NIKAH_STATE",
                    "Nikah is already " + state.getNikahState() + "."
            );
        }

        String previous = state.getNikahState().name();
        state.setNikahState(NikahState.NIKAH_DISCUSSION_STARTED);
        if (trimToNull(request.getNotes()) != null) {
            state.setNikahNotes(trimToNull(request.getNotes()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        appendEvent(
                proposal, null, MilestoneCategory.NIKAH, MilestoneEventType.NIKAH_DISCUSSION_STARTED,
                ctx, previous, NikahState.NIKAH_DISCUSSION_STARTED.name(), Instant.now(), state.getNikahTimezone(),
                trimToNull(request.getNotes()), ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, null, idemKey
        );
    }

    private void applyProposeNikah(Proposal proposal, ActorContext ctx, ProposeNikahRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertNikahEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getNikahState() == NikahState.NIKAH_VERIFICATION_PENDING
                || state.getNikahState() == NikahState.NIKAH_COMPLETED_VERIFIED) {
            throw new LifecycleConflictException(
                    "NIKAH_ALREADY_COMPLETED_OR_PENDING",
                    "Cannot propose a new Nikah date when state is " + state.getNikahState() + "."
            );
        }

        String previous = state.getNikahState().name();
        Instant now = Instant.now();
        String timezone = normalizeTimezone(request.getTimezone());

        // CRITICAL INVARIANT: Rescheduling / proposing a new Nikah date invalidates prior confirmations.
        resetNikahConfirmations(state);
        state.setNikahProposedDate(request.getProposedDate());
        state.setNikahTimezone(timezone);
        if (trimToNull(request.getVenueOrInstructions()) != null) {
            state.setNikahVenueOrInstructions(trimToNull(request.getVenueOrInstructions()));
        }
        state.setNikahProposedByActorType(ctx.actorType());
        state.setNikahProposedByProfile(ctx.actorProfile());
        state.setNikahCancelReason(null);
        if (trimToNull(request.getNotes()) != null) {
            state.setNikahNotes(trimToNull(request.getNotes()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }

        FamilyConsentAuthorization primaryAuth = applyInitialNikahConfirmations(proposal, state, ctx, request, now, idemKey);

        if (state.isNikahFromConfirmed() && state.isNikahToConfirmed()) {
            state.setNikahState(NikahState.NIKAH_DATE_FIXED);
            state.setNikahFixedDate(state.getNikahProposedDate());
        } else if (state.isNikahFromConfirmed() || state.isNikahToConfirmed()) {
            state.setNikahState(NikahState.NIKAH_CONFIRMATION_PENDING);
            state.setNikahFixedDate(null);
        } else {
            state.setNikahState(NikahState.NIKAH_PROPOSED);
            state.setNikahFixedDate(null);
        }
        stateRepository.saveAndFlush(state);

        MilestoneEventType eventType = state.getNikahState() == NikahState.NIKAH_DATE_FIXED
                ? MilestoneEventType.NIKAH_DATE_FIXED
                : MilestoneEventType.NIKAH_PROPOSED;

        appendEvent(
                proposal, null, MilestoneCategory.NIKAH, eventType, ctx,
                previous, state.getNikahState().name(), state.getNikahProposedDate(), timezone,
                trimToNull(request.getNotes()), ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, primaryAuth, idemKey
        );
        appendCrmTimeline(
                proposal,
                eventType == MilestoneEventType.NIKAH_DATE_FIXED ? CrmTimelineEventType.NIKAH_DATE_FIXED : CrmTimelineEventType.NIKAH_PROPOSED,
                eventType == MilestoneEventType.NIKAH_DATE_FIXED ? "Nikah date fixed (both families confirmed)" : "Nikah date proposed",
                "Nikah date: " + state.getNikahProposedDate() + " (" + state.getNikahState() + ")",
                ctx
        );
    }

    private void assertConfirmationDate(ConfirmMilestoneSideRequest request, Instant currentDate) {
        if (request.getExpectedDate() != null && !request.getExpectedDate().equals(currentDate)) {
            throw new LifecycleConflictException(
                    "STALE_CONFIRMATION_DATE", "The proposed date changed. Review the current date before confirming.");
        }
    }

    private void applyConfirmNikah(Proposal proposal, ActorContext ctx, ConfirmMilestoneSideRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertNikahEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        assertConfirmationDate(request, state.getNikahProposedDate());
        if (state.getNikahProposedDate() == null
                || (state.getNikahState() != NikahState.NIKAH_PROPOSED
                && state.getNikahState() != NikahState.NIKAH_CONFIRMATION_PENDING)) {
            throw new LifecycleConflictException(
                    "NO_PENDING_NIKAH_DATE",
                    "An active proposed Nikah date is required before confirmation. Current state: " + state.getNikahState()
            );
        }

        RelationshipFamilySide side = request.getFamilySide();
        boolean alreadyConfirmed = side == RelationshipFamilySide.FROM_FAMILY
                ? state.isNikahFromConfirmed()
                : state.isNikahToConfirmed();
        if (alreadyConfirmed) {
            throw new LifecycleConflictException(
                    "ALREADY_CONFIRMED",
                    side.name() + " has already confirmed the proposed Nikah date."
            );
        }

        String previous = state.getNikahState().name();
        FamilyConsentAuthorization auth = recordSideConsent(
                proposal, side, AuthorizedActionType.CONFIRM_NIKAH_DATE, ctx,
                Boolean.TRUE.equals(request.getGuardianConfirmed()) || Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                request.getGuardianName(), request.getGuardianRelation(),
                request.getAuthorizationSource(), request.getEvidenceReference(),
                "Confirm Nikah date " + state.getNikahProposedDate(),
                idemKey != null ? idemKey + ":" + side.name() : null
        );

        Instant now = Instant.now();
        LifecycleActorType eff = auth.getActorType() != null ? auth.getActorType() : ctx.actorType();
        if (side == RelationshipFamilySide.FROM_FAMILY) {
            state.setNikahFromConfirmed(true);
            state.setNikahFromConfirmedAt(now);
            state.setNikahFromActorType(eff);
            state.setNikahFromAuthorization(auth);
        } else {
            state.setNikahToConfirmed(true);
            state.setNikahToConfirmedAt(now);
            state.setNikahToActorType(eff);
            state.setNikahToAuthorization(auth);
        }

        boolean bothConfirmed = state.isNikahFromConfirmed() && state.isNikahToConfirmed();
        if (bothConfirmed) {
            state.setNikahState(NikahState.NIKAH_DATE_FIXED);
            state.setNikahFixedDate(state.getNikahProposedDate());
        } else {
            state.setNikahState(NikahState.NIKAH_CONFIRMATION_PENDING);
            state.setNikahFixedDate(null);
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        MilestoneEventType eventType = bothConfirmed
                ? MilestoneEventType.NIKAH_DATE_FIXED
                : MilestoneEventType.NIKAH_CONFIRMED_BY_SIDE;

        appendEvent(
                proposal, null, MilestoneCategory.NIKAH, eventType, ctx,
                previous, state.getNikahState().name(),
                bothConfirmed ? state.getNikahFixedDate() : state.getNikahProposedDate(),
                state.getNikahTimezone(), trimToNull(request.getNotes()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, auth, idemKey
        );
        appendCrmTimeline(
                proposal,
                bothConfirmed ? CrmTimelineEventType.NIKAH_DATE_FIXED : CrmTimelineEventType.NIKAH_CONFIRMED,
                bothConfirmed ? "Nikah date officially fixed (both families confirmed)" : "Nikah date confirmed by " + side.name(),
                "Nikah date: " + state.getNikahProposedDate() + " (" + state.getNikahState() + ")",
                ctx
        );
    }

    private void applyPostponeNikah(Proposal proposal, ActorContext ctx, PostponeNikahRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertNikahEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getNikahState() == NikahState.NONE
                || state.getNikahState() == NikahState.NIKAH_CANCELLED
                || state.getNikahState() == NikahState.NIKAH_VERIFICATION_PENDING
                || state.getNikahState() == NikahState.NIKAH_COMPLETED_VERIFIED) {
            throw new LifecycleConflictException(
                    "INVALID_NIKAH_STATE",
                    "Nikah cannot be postponed from state " + state.getNikahState() + "."
            );
        }

        String previous = state.getNikahState().name();
        resetNikahConfirmations(state);
        if (request.getNewProposedDate() != null) {
            state.setNikahProposedDate(request.getNewProposedDate());
            state.setNikahState(NikahState.NIKAH_PROPOSED);
            if (trimToNull(request.getTimezone()) != null) {
                state.setNikahTimezone(normalizeTimezone(request.getTimezone()));
            }
        } else {
            state.setNikahProposedDate(null);
            state.setNikahState(NikahState.NIKAH_POSTPONED);
        }
        if (trimToNull(request.getVenueOrInstructions()) != null) {
            state.setNikahVenueOrInstructions(trimToNull(request.getVenueOrInstructions()));
        }
        if (trimToNull(request.getReason()) != null) {
            state.setNikahNotes(trimToNull(request.getReason()));
        }
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        appendEvent(
                proposal, null, MilestoneCategory.NIKAH,
                request.getNewProposedDate() != null ? MilestoneEventType.NIKAH_RESCHEDULED : MilestoneEventType.NIKAH_POSTPONED,
                ctx, previous, state.getNikahState().name(), request.getNewProposedDate(),
                state.getNikahTimezone(), trimToNull(request.getReason()),
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, null, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.NIKAH_POSTPONED,
                "Nikah postponed — prior confirmations cleared",
                "Nikah moved from " + previous + " to " + state.getNikahState()
                        + (request.getReason() != null ? ". Reason: " + request.getReason().trim() : ""), ctx);
    }

    private void applyCancelNikah(Proposal proposal, ActorContext ctx, CancelMilestoneRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getNikahState() == NikahState.NONE
                || state.getNikahState() == NikahState.NIKAH_CANCELLED
                || state.getNikahState() == NikahState.NIKAH_VERIFICATION_PENDING
                || state.getNikahState() == NikahState.NIKAH_COMPLETED_VERIFIED) {
            throw new LifecycleConflictException(
                    "INVALID_NIKAH_STATE",
                    "Nikah cannot be cancelled from state " + state.getNikahState() + "."
            );
        }

        String previous = state.getNikahState().name();
        resetNikahConfirmations(state);
        state.setNikahState(NikahState.NIKAH_CANCELLED);
        state.setNikahCancelReason(trimToNull(request.getReason()));
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        // Cancelling Nikah milestone alone does NOT cancel the formal Proposal.
        appendEvent(
                proposal, null, MilestoneCategory.NIKAH, MilestoneEventType.NIKAH_CANCELLED,
                ctx, previous, NikahState.NIKAH_CANCELLED.name(), Instant.now(), state.getNikahTimezone(),
                trimToNull(request.getReason()), ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, null, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.NIKAH_CANCELLED,
                "Scheduled Nikah cancelled",
                "Nikah milestone cancelled (" + (request.getReason() != null ? request.getReason().trim() : "No reason")
                        + "). Proposal remains intact unless explicitly closed as broken.", ctx);
    }

    private void applyReportNikahCompletion(Proposal proposal, ActorContext ctx, ReportNikahCompletionRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        assertActiveSafetyAndConsent(proposal);
        assertNikahEligible(proposal);

        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getNikahState() != NikahState.NIKAH_DATE_FIXED
                && state.getNikahState() != NikahState.NIKAH_VERIFICATION_PENDING) {
            throw new LifecycleConflictException(
                    "NIKAH_NOT_DATE_FIXED",
                    "Nikah completion can only be reported after NIKAH_DATE_FIXED. Current state: " + state.getNikahState()
            );
        }

        RelationshipFamilySide side = request.getFamilySide();
        if (side == RelationshipFamilySide.FROM_FAMILY && state.isNikahCompletionFromConfirmed()) {
            throw new LifecycleConflictException("ALREADY_REPORTED", "From family has already reported Nikah completion.");
        }
        if (side == RelationshipFamilySide.TO_FAMILY && state.isNikahCompletionToConfirmed()) {
            throw new LifecycleConflictException("ALREADY_REPORTED", "To family has already reported Nikah completion.");
        }

        FamilyConsentAuthorization auth = recordSideConsent(
                proposal, side, AuthorizedActionType.REPORT_NIKAH_COMPLETION, ctx,
                Boolean.TRUE.equals(request.getGuardianConfirmed()) || Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                request.getGuardianName(), request.getGuardianRelation(),
                trimToNull(request.getReportSource()) != null ? trimToNull(request.getReportSource()) : "FAMILY_REPORT",
                request.getReportReference(),
                "Report Nikah completion",
                idemKey != null ? idemKey + ":" + side.name() : null
        );

        String previous = state.getNikahState().name();
        Instant now = Instant.now();
        Instant ceremonyAt = request.getCeremonyCompletedAt() != null
                ? request.getCeremonyCompletedAt()
                : (state.getNikahCeremonyCompletedAt() != null ? state.getNikahCeremonyCompletedAt() : now);

        if (state.getNikahCompletionReportedAt() == null) {
            state.setNikahCompletionReportedAt(now);
            state.setNikahCompletionReportedBySide(side.name());
            state.setNikahCompletionReportedByActor(ctx.actorType());
        }
        state.setNikahCeremonyCompletedAt(ceremonyAt);
        state.setNikahCompletionReportSource(trimToNull(request.getReportSource()) != null ? trimToNull(request.getReportSource()) : "FAMILY_REPORT");
        if (trimToNull(request.getReportReference()) != null) {
            state.setNikahCompletionReportRef(trimToNull(request.getReportReference()));
        }

        if (side == RelationshipFamilySide.FROM_FAMILY) {
            state.setNikahCompletionFromConfirmed(true);
        } else {
            state.setNikahCompletionToConfirmed(true);
        }

        // CRITICAL INVARIANT: Single or bilateral completion report ALWAYS lands in PENDING_REVIEW until verified under policy!
        state.setNikahState(NikahState.NIKAH_VERIFICATION_PENDING);
        state.setNikahVerificationStatus(NikahVerificationStatus.PENDING_REVIEW);
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setNikahCrmNotes(appendLine(state.getNikahCrmNotes(), request.getInternalCrmNotes()));
        }
        stateRepository.saveAndFlush(state);

        appendEvent(
                proposal, null, MilestoneCategory.NIKAH, MilestoneEventType.NIKAH_COMPLETION_REPORTED,
                ctx, previous, NikahState.NIKAH_VERIFICATION_PENDING.name(), ceremonyAt, state.getNikahTimezone(),
                trimToNull(request.getNotes()) != null ? trimToNull(request.getNotes()) : "Nikah completion reported by " + side.name() + " (awaiting verification)",
                ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, auth, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.NIKAH_COMPLETION_REPORTED,
                "Nikah completion reported (" + side.name() + ")",
                "Awaiting verification review before closure. FromConfirmed=" + state.isNikahCompletionFromConfirmed()
                        + ", ToConfirmed=" + state.isNikahCompletionToConfirmed(), ctx);
    }

    private void applyCloseBroken(Proposal proposal, ActorContext ctx, CloseRelationshipBrokenRequest request) {
        String idemKey = trimToNull(request.getIdempotencyKey());
        if (isIdempotentReplay(proposal.getId(), idemKey)) {
            return;
        }
        RelationshipMilestoneState state = getOrCreateState(proposal);
        if (state.getRelationshipOutcome() == RelationshipOutcome.SUCCESSFULLY_COMPLETED) {
            throw new LifecycleConflictException(
                    "ALREADY_COMPLETED_SUCCESS",
                    "A successfully closed marriage cannot be closed as broken without explicit Admin outcome correction."
            );
        }
        if (state.getRelationshipOutcome() == RelationshipOutcome.BROKEN_CANCELLED
                || state.getRelationshipOutcome() == RelationshipOutcome.WITHDRAWN_OR_CLOSED) {
            return;
        }

        Instant now = Instant.now();
        boolean withdrawn = isPairConsentWithdrawn(proposal);
        RelationshipOutcome targetOutcome = withdrawn ? RelationshipOutcome.WITHDRAWN_OR_CLOSED : RelationshipOutcome.BROKEN_CANCELLED;
        String previous = state.getRelationshipOutcome().name();
        String closureBizId = generateClosureBusinessId();
        String reason = trimToNull(request.getReason()) != null ? trimToNull(request.getReason()) : "Relationship discontinued";
        String categoryPrefix = trimToNull(request.getBrokenCategory()) != null ? "[" + request.getBrokenCategory().trim() + "] " : "";

        state.setRelationshipOutcome(targetOutcome);
        state.setOutcomeBusinessId(closureBizId);
        state.setOutcomeReason(categoryPrefix + reason);
        if (ctx.adminMode() && trimToNull(request.getInternalCrmNotes()) != null) {
            state.setOutcomeCrmNotes(appendLine(state.getOutcomeCrmNotes(), request.getInternalCrmNotes()));
        }
        state.setOutcomeClosedAt(now);
        state.setOutcomeClosedByActorType(ctx.actorType());
        state.setOutcomeClosedByEmployee(ctx.employee());
        state.setOutcomeClosedByUser(ctx.user());
        state.setCrmCaseClosedOnOutcome(false);

        if (state.getNikahState() != NikahState.NONE
                && state.getNikahState() != NikahState.NIKAH_CANCELLED
                && state.getNikahState() != NikahState.NIKAH_COMPLETED_VERIFIED) {
            resetNikahConfirmations(state);
            state.setNikahState(NikahState.NIKAH_CANCELLED);
            state.setNikahCancelReason(state.getOutcomeReason());
        }
        stateRepository.saveAndFlush(state);

        // Transition underlying Proposal to CANCELLED if still active (cascades to meetings, RishtaRequest, chat & Parda)
        if (proposal.getStatus() != null && !ProposalTransitionPolicy.TERMINAL_STATUSES.contains(proposal.getStatus())
                && proposalLifecycleService != null) {
            proposalLifecycleService.applyTransition(
                    proposal,
                    ProposalLifecycleService.TransitionCommand.builder()
                            .targetStatus(ProposalStatus.CANCELLED)
                            .note(state.getOutcomeReason())
                            .actorType(ctx.actorType())
                            .actorEmployee(ctx.employee())
                            .actorUser(ctx.user())
                            .actorDisplayName(ctx.displayName())
                            .pipelineContext(ctx.adminMode())
                            .syncLinkedRishtaRequest(true)
                            .build()
            );
        }

        appendEvent(
                proposal, null, MilestoneCategory.OUTCOME, MilestoneEventType.RELATIONSHIP_CLOSED_BROKEN,
                ctx, previous, targetOutcome.name(), now, state.getNikahTimezone(),
                state.getOutcomeReason(), ctx.adminMode() ? trimToNull(request.getInternalCrmNotes()) : null, null, idemKey
        );
        appendCrmTimeline(proposal, CrmTimelineEventType.RELATIONSHIP_CLOSED_BROKEN,
                "Relationship closed as broken/cancelled (" + closureBizId + ")",
                state.getOutcomeReason() + " (CRM Case kept active for ongoing family assistance)", ctx);
        auditLogService.record(AuditAction.PIPELINE_CLOSED, AuditEntityType.PROPOSAL, proposal.getId(),
                "Broken/cancelled closure " + closureBizId + ": " + state.getOutcomeReason());

        if (profileAvailabilityService != null) {
            profileAvailabilityService.releaseOrFinalizeOnOutcome(
                    proposal,
                    ProfileAvailabilityService.OutcomeLockAction.RELEASE,
                    state.getOutcomeReason(),
                    ctx.actorType(),
                    ctx.employee()
            );
        }
    }

    // -------------------------------------------------------------------------
    // Lifecycle Integration Hook from ProposalLifecycleService
    // -------------------------------------------------------------------------

    @Transactional
    public void handleProposalTerminated(
            Proposal proposal,
            LifecycleActorType actorType,
            EmployeeAccount employee,
            UserAccount user,
            String actorName,
            String reason
    ) {
        if (proposal == null) {
            return;
        }
        RelationshipMilestoneState state = stateRepository.findByProposalId(proposal.getId()).orElse(null);
        List<RelationshipMeeting> openMeetings = meetingRepository.findByProposalIdAndStatusIn(proposal.getId(), OPEN_MEETING_STATUSES);
        if (state == null && openMeetings.isEmpty()) {
            return;
        }

        Instant now = Instant.now();
        String cancelNote = reason != null && !reason.isBlank()
                ? reason
                : "Closed due to formal proposal status " + proposal.getStatus().name();

        for (RelationshipMeeting open : openMeetings) {
            open.setStatus(MeetingStatus.CANCELLED);
            open.setCancelReason(cancelNote);
            open.setCancelledAt(now);
            meetingRepository.save(open);
        }

        if (state != null) {
            if (!openMeetings.isEmpty()) {
                state.setMeetingState("MEETING_CANCELLED");
            }
            if (state.getEngagementState() != EngagementState.ENGAGEMENT_COMPLETED
                    && state.getEngagementState() != EngagementState.ENGAGEMENT_CANCELLED
                    && state.getEngagementState() != EngagementState.NONE) {
                resetEngagementConfirmations(state);
                state.setEngagementState(EngagementState.ENGAGEMENT_CANCELLED);
                state.setEngagementCancelReason(cancelNote);
            }
            if (state.getNikahState() != null
                    && state.getNikahState() != NikahState.NONE
                    && state.getNikahState() != NikahState.NIKAH_CANCELLED
                    && state.getNikahState() != NikahState.NIKAH_COMPLETED_VERIFIED) {
                resetNikahConfirmations(state);
                state.setNikahState(NikahState.NIKAH_CANCELLED);
                state.setNikahCancelReason(cancelNote);
            }
            if (state.getRelationshipOutcome() == RelationshipOutcome.ACTIVE) {
                state.setRelationshipOutcome(RelationshipOutcome.BROKEN_CANCELLED);
                boolean hadSeriousMilestone = (state.getEngagementState() != null && state.getEngagementState() != EngagementState.NONE)
                        || (state.getNikahState() != null && state.getNikahState() != NikahState.NONE);
                if (hadSeriousMilestone && state.getOutcomeBusinessId() == null) {
                    state.setOutcomeBusinessId(generateClosureBusinessId());
                }
                state.setOutcomeReason(cancelNote);
                state.setOutcomeClosedAt(now);
                state.setOutcomeClosedByActorType(actorType);
                state.setOutcomeClosedByEmployee(employee);
                state.setOutcomeClosedByUser(user);
            }
            stateRepository.save(state);
        }

        ActorContext ctx = new ActorContext(
                actorType == LifecycleActorType.EMPLOYEE,
                actorType != null ? actorType : LifecycleActorType.SYSTEM,
                employee,
                user,
                null,
                null,
                actorName != null ? actorName : "System"
        );
        appendEvent(
                proposal,
                openMeetings.isEmpty() ? null : openMeetings.get(0),
                MilestoneCategory.ENGAGEMENT,
                MilestoneEventType.PROPOSAL_CANCELLED_CASCADE,
                ctx,
                null,
                "RELATIONSHIP_CANCELLED",
                now,
                "Asia/Kolkata",
                cancelNote,
                null,
                null,
                null
        );
    }

    // -------------------------------------------------------------------------
    // Internal Helpers
    // -------------------------------------------------------------------------

    private FamilyConsentAuthorization applyInitialMeetingConfirmations(
            Proposal proposal,
            RelationshipMeeting meeting,
            ActorContext ctx,
            Boolean confirmForProposingSide,
            Boolean confirmFromFamily,
            Boolean confirmToFamily,
            Boolean guardianConfirmed,
            String guardianName,
            String guardianRelation,
            String fromSource,
            String fromEvidence,
            String toSource,
            String toEvidence,
            String idemKey
    ) {
        Instant now = Instant.now();
        FamilyConsentAuthorization primaryAuth = null;
        if (!ctx.adminMode()) {
            boolean confirmOwn = confirmForProposingSide == null || Boolean.TRUE.equals(confirmForProposingSide);
            if (confirmOwn) {
                FamilyConsentAuthorization auth = recordSideConsent(
                        proposal,
                        ctx.customerSide(),
                        AuthorizedActionType.CONFIRM_FAMILY_MEETING,
                        ctx,
                        Boolean.TRUE.equals(guardianConfirmed),
                        guardianName,
                        guardianRelation,
                        null,
                        null,
                        "Propose and confirm meeting " + meeting.getBusinessId(),
                        idemKey != null ? idemKey + ":" + ctx.customerSide().name() : null
                );
                primaryAuth = auth;
                LifecycleActorType eff = auth.getActorType() != null ? auth.getActorType() : ctx.actorType();
                if (ctx.customerSide() == RelationshipFamilySide.FROM_FAMILY) {
                    meeting.setFromConfirmed(true);
                    meeting.setFromConfirmedAt(now);
                    meeting.setFromConfirmedActorType(eff);
                    meeting.setFromAuthorization(auth);
                } else {
                    meeting.setToConfirmed(true);
                    meeting.setToConfirmedAt(now);
                    meeting.setToConfirmedActorType(eff);
                    meeting.setToAuthorization(auth);
                }
            }
        } else {
            if (Boolean.TRUE.equals(confirmFromFamily)) {
                FamilyConsentAuthorization fromAuth = recordSideConsent(
                        proposal,
                        RelationshipFamilySide.FROM_FAMILY,
                        AuthorizedActionType.CONFIRM_FAMILY_MEETING,
                        ctx,
                        true,
                        guardianName,
                        guardianRelation,
                        fromSource,
                        fromEvidence,
                        "CRM-assisted meeting confirmation for From family (" + meeting.getBusinessId() + ")",
                        idemKey != null ? idemKey + ":FROM" : null
                );
                primaryAuth = fromAuth;
                meeting.setFromConfirmed(true);
                meeting.setFromConfirmedAt(now);
                meeting.setFromConfirmedActorType(LifecycleActorType.EMPLOYEE);
                meeting.setFromAuthorization(fromAuth);
            }
            if (Boolean.TRUE.equals(confirmToFamily)) {
                FamilyConsentAuthorization toAuth = recordSideConsent(
                        proposal,
                        RelationshipFamilySide.TO_FAMILY,
                        AuthorizedActionType.CONFIRM_FAMILY_MEETING,
                        ctx,
                        true,
                        guardianName,
                        guardianRelation,
                        toSource,
                        toEvidence,
                        "CRM-assisted meeting confirmation for To family (" + meeting.getBusinessId() + ")",
                        idemKey != null ? idemKey + ":TO" : null
                );
                if (primaryAuth == null) primaryAuth = toAuth;
                meeting.setToConfirmed(true);
                meeting.setToConfirmedAt(now);
                meeting.setToConfirmedActorType(LifecycleActorType.EMPLOYEE);
                meeting.setToAuthorization(toAuth);
            }
        }

        if (meeting.isFromConfirmed() && meeting.isToConfirmed()) {
            meeting.setStatus(MeetingStatus.SCHEDULED);
        } else if (meeting.isFromConfirmed() || meeting.isToConfirmed()) {
            meeting.setStatus(MeetingStatus.AWAITING_CONFIRMATION);
        } else {
            meeting.setStatus(MeetingStatus.PROPOSED);
        }
        return primaryAuth;
    }

    private FamilyConsentAuthorization applyInitialEngagementConfirmations(
            Proposal proposal,
            RelationshipMilestoneState state,
            ActorContext ctx,
            ProposeEngagementRequest request,
            Instant now,
            String idemKey
    ) {
        FamilyConsentAuthorization primaryAuth = null;
        if (!ctx.adminMode()) {
            boolean confirmOwn = request.getConfirmForProposingSide() == null || Boolean.TRUE.equals(request.getConfirmForProposingSide());
            if (confirmOwn) {
                FamilyConsentAuthorization auth = recordSideConsent(
                        proposal,
                        ctx.customerSide(),
                        AuthorizedActionType.CONFIRM_ENGAGEMENT_DATE,
                        ctx,
                        Boolean.TRUE.equals(request.getGuardianConfirmed()) || Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                        request.getGuardianName(),
                        request.getGuardianRelation(),
                        null,
                        null,
                        "Propose and confirm engagement date " + request.getProposedDate(),
                        idemKey != null ? idemKey + ":" + ctx.customerSide().name() : null
                );
                primaryAuth = auth;
                LifecycleActorType eff = auth.getActorType() != null ? auth.getActorType() : ctx.actorType();
                if (ctx.customerSide() == RelationshipFamilySide.FROM_FAMILY) {
                    state.setEngagementFromConfirmed(true);
                    state.setEngagementFromConfirmedAt(now);
                    state.setEngagementFromActorType(eff);
                    state.setEngagementFromAuthorization(auth);
                } else {
                    state.setEngagementToConfirmed(true);
                    state.setEngagementToConfirmedAt(now);
                    state.setEngagementToActorType(eff);
                    state.setEngagementToAuthorization(auth);
                }
            }
        } else {
            if (Boolean.TRUE.equals(request.getConfirmFromFamily())) {
                FamilyConsentAuthorization fromAuth = recordSideConsent(
                        proposal,
                        RelationshipFamilySide.FROM_FAMILY,
                        AuthorizedActionType.CONFIRM_ENGAGEMENT_DATE,
                        ctx,
                        true,
                        request.getGuardianName(),
                        request.getGuardianRelation(),
                        request.getFromAuthorizationSource(),
                        request.getFromEvidenceReference(),
                        "CRM-assisted engagement date confirmation for From family",
                        idemKey != null ? idemKey + ":FROM" : null
                );
                primaryAuth = fromAuth;
                state.setEngagementFromConfirmed(true);
                state.setEngagementFromConfirmedAt(now);
                state.setEngagementFromActorType(LifecycleActorType.EMPLOYEE);
                state.setEngagementFromAuthorization(fromAuth);
            }
            if (Boolean.TRUE.equals(request.getConfirmToFamily())) {
                FamilyConsentAuthorization toAuth = recordSideConsent(
                        proposal,
                        RelationshipFamilySide.TO_FAMILY,
                        AuthorizedActionType.CONFIRM_ENGAGEMENT_DATE,
                        ctx,
                        true,
                        request.getGuardianName(),
                        request.getGuardianRelation(),
                        request.getToAuthorizationSource(),
                        request.getToEvidenceReference(),
                        "CRM-assisted engagement date confirmation for To family",
                        idemKey != null ? idemKey + ":TO" : null
                );
                if (primaryAuth == null) primaryAuth = toAuth;
                state.setEngagementToConfirmed(true);
                state.setEngagementToConfirmedAt(now);
                state.setEngagementToActorType(LifecycleActorType.EMPLOYEE);
                state.setEngagementToAuthorization(toAuth);
            }
        }
        return primaryAuth;
    }

    private FamilyConsentAuthorization recordSideConsent(
            Proposal proposal,
            RelationshipFamilySide side,
            AuthorizedActionType actionType,
            ActorContext ctx,
            boolean guardianConfirmed,
            String guardianName,
            String guardianRelation,
            String authorizationSource,
            String evidenceReference,
            String consentScope,
            String consentIdempotencyKey
    ) {
        UserProfile authorizingProfile = side == RelationshipFamilySide.FROM_FAMILY
                ? proposal.getFromProfile()
                : proposal.getToProfile();
        UserProfile counterpartyProfile = side == RelationshipFamilySide.FROM_FAMILY
                ? proposal.getToProfile()
                : proposal.getFromProfile();

        ParentRelation relation = parseGuardianRelation(guardianRelation);

        if (ctx.adminMode()) {
            return familyConsentService.recordCrmAssistedAuthorization(
                    authorizingProfile,
                    counterpartyProfile,
                    ctx.employee(),
                    true,
                    guardianName,
                    relation,
                    authorizationSource,
                    evidenceReference,
                    consentScope,
                    actionType,
                    Instant.now(),
                    consentIdempotencyKey,
                    null,
                    proposal
            );
        } else {
            return familyConsentService.recordCustomerOrGuardianAuthorization(
                    authorizingProfile,
                    counterpartyProfile,
                    ctx.user().getId(),
                    guardianConfirmed,
                    guardianName,
                    relation,
                    actionType,
                    consentScope,
                    consentIdempotencyKey,
                    null,
                    proposal,
                    proposal.getRishtaRequest()
            );
        }
    }

    private void resetEngagementConfirmations(RelationshipMilestoneState state) {
        state.setEngagementFixedDate(null);
        state.setEngagementFromConfirmed(false);
        state.setEngagementFromConfirmedAt(null);
        state.setEngagementFromActorType(null);
        state.setEngagementFromAuthorization(null);
        state.setEngagementToConfirmed(false);
        state.setEngagementToConfirmedAt(null);
        state.setEngagementToActorType(null);
        state.setEngagementToAuthorization(null);
    }

    private void resetNikahConfirmations(RelationshipMilestoneState state) {
        state.setNikahFixedDate(null);
        state.setNikahFromConfirmed(false);
        state.setNikahFromConfirmedAt(null);
        state.setNikahFromActorType(null);
        state.setNikahFromAuthorization(null);
        state.setNikahToConfirmed(false);
        state.setNikahToConfirmedAt(null);
        state.setNikahToActorType(null);
        state.setNikahToAuthorization(null);
        state.setNikahCompletionFromConfirmed(false);
        state.setNikahCompletionToConfirmed(false);
        if (state.getNikahVerificationStatus() == NikahVerificationStatus.PENDING_REVIEW
                || state.getNikahVerificationStatus() == NikahVerificationStatus.REJECTED) {
            state.setNikahVerificationStatus(NikahVerificationStatus.NOT_REPORTED);
        }
    }

    private FamilyConsentAuthorization applyInitialNikahConfirmations(
            Proposal proposal,
            RelationshipMilestoneState state,
            ActorContext ctx,
            ProposeNikahRequest request,
            Instant now,
            String idemKey
    ) {
        FamilyConsentAuthorization primaryAuth = null;
        if (!ctx.adminMode()) {
            boolean confirmOwn = request.getConfirmForProposingSide() == null || Boolean.TRUE.equals(request.getConfirmForProposingSide());
            if (confirmOwn) {
                FamilyConsentAuthorization auth = recordSideConsent(
                        proposal, ctx.customerSide(), AuthorizedActionType.CONFIRM_NIKAH_DATE, ctx,
                        Boolean.TRUE.equals(request.getGuardianConfirmed()) || Boolean.TRUE.equals(request.getWaliAuthorizationConfirmed()),
                        request.getGuardianName(), request.getGuardianRelation(), null, null,
                        "Propose and confirm Nikah date " + request.getProposedDate(),
                        idemKey != null ? idemKey + ":" + ctx.customerSide().name() : null
                );
                primaryAuth = auth;
                LifecycleActorType eff = auth.getActorType() != null ? auth.getActorType() : ctx.actorType();
                if (ctx.customerSide() == RelationshipFamilySide.FROM_FAMILY) {
                    state.setNikahFromConfirmed(true);
                    state.setNikahFromConfirmedAt(now);
                    state.setNikahFromActorType(eff);
                    state.setNikahFromAuthorization(auth);
                } else {
                    state.setNikahToConfirmed(true);
                    state.setNikahToConfirmedAt(now);
                    state.setNikahToActorType(eff);
                    state.setNikahToAuthorization(auth);
                }
            }
        } else {
            if (Boolean.TRUE.equals(request.getConfirmFromFamily())) {
                FamilyConsentAuthorization fromAuth = recordSideConsent(
                        proposal, RelationshipFamilySide.FROM_FAMILY, AuthorizedActionType.CONFIRM_NIKAH_DATE, ctx,
                        true, request.getGuardianName(), request.getGuardianRelation(),
                        request.getFromAuthorizationSource(), request.getFromEvidenceReference(),
                        "CRM-assisted Nikah date confirmation for From family",
                        idemKey != null ? idemKey + ":FROM" : null
                );
                primaryAuth = fromAuth;
                state.setNikahFromConfirmed(true);
                state.setNikahFromConfirmedAt(now);
                state.setNikahFromActorType(LifecycleActorType.EMPLOYEE);
                state.setNikahFromAuthorization(fromAuth);
            }
            if (Boolean.TRUE.equals(request.getConfirmToFamily())) {
                FamilyConsentAuthorization toAuth = recordSideConsent(
                        proposal, RelationshipFamilySide.TO_FAMILY, AuthorizedActionType.CONFIRM_NIKAH_DATE, ctx,
                        true, request.getGuardianName(), request.getGuardianRelation(),
                        request.getToAuthorizationSource(), request.getToEvidenceReference(),
                        "CRM-assisted Nikah date confirmation for To family",
                        idemKey != null ? idemKey + ":TO" : null
                );
                if (primaryAuth == null) primaryAuth = toAuth;
                state.setNikahToConfirmed(true);
                state.setNikahToConfirmedAt(now);
                state.setNikahToActorType(LifecycleActorType.EMPLOYEE);
                state.setNikahToAuthorization(toAuth);
            }
        }
        return primaryAuth;
    }

    private void assertNikahEligible(Proposal proposal) {
        if (proposal.getStatus() != ProposalStatus.ACCEPTED) {
            throw new LifecycleConflictException(
                    "NIKAH_REQUIRES_ACCEPTED_PROPOSAL",
                    "Nikah actions require an ACCEPTED formal proposal. Current status: " + proposal.getStatus()
            );
        }
        RelationshipMilestoneState existing = stateRepository.findByProposalId(proposal.getId()).orElse(null);
        if (existing != null && existing.getRelationshipOutcome() != null
                && existing.getRelationshipOutcome() != RelationshipOutcome.ACTIVE) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_ALREADY_CLOSED",
                    "Relationship is closed with outcome " + existing.getRelationshipOutcome() + "."
            );
        }
        if (existing != null && (existing.getEngagementState() == EngagementState.ENGAGEMENT_PROPOSED
                || existing.getEngagementState() == EngagementState.ENGAGEMENT_CONFIRMATION_PENDING
                || existing.getEngagementState() == EngagementState.ENGAGEMENT_DATE_FIXED)) {
            throw new LifecycleConflictException(
                    "ENGAGEMENT_STILL_OPEN",
                    "Complete, postpone, or cancel the active Engagement milestone before scheduling Nikah."
            );
        }
    }

    private String generateClosureBusinessId() {
        return BusinessIdGeneratorService.getInstance() != null
                ? BusinessIdGeneratorService.getInstance().generate(BusinessIdGeneratorService.EntityPrefix.OUTCOME_CLOSURE)
                : BusinessIdGeneratorService.fallbackId(BusinessIdGeneratorService.EntityPrefix.OUTCOME_CLOSURE);
    }

    private void updateStateAfterMeetingChange(RelationshipMilestoneState state, RelationshipMeeting meeting, Instant now) {
        state.setActiveMeeting(meeting);
        state.setMeetingState(RelationshipMilestoneState.toSummaryMeetingState(meeting.getStatus()));
        if (state.getDiscussionState() == DiscussionState.NOT_STARTED) {
            state.setDiscussionState(DiscussionState.DISCUSSION_STARTED);
            if (state.getDiscussionStartedAt() == null) {
                state.setDiscussionStartedAt(now);
            }
            state.setDiscussionUpdatedAt(now);
        }
        stateRepository.saveAndFlush(state);
    }

    private void createFollowUpForMeeting(Proposal proposal, EmployeeAccount employee, RelationshipMeeting meeting) {
        CrmFollowUp followUp = new CrmFollowUp();
        followUp.setCrmCase(proposal.getCrmCase());
        followUp.setProposal(proposal);
        followUp.setAssignedEmployee(employee);
        followUp.setScheduledAt(meeting.getScheduledAt());
        followUp.setStatus(CrmFollowUpStatus.SCHEDULED);
        followUp.setChannel(switch (meeting.getMeetingType()) {
            case PHONE_CALL -> CrmFollowUpChannel.PHONE;
            case VIDEO_CALL -> CrmFollowUpChannel.WHATSAPP;
            default -> CrmFollowUpChannel.OFFLINE;
        });
        followUp.setPurpose("Family Meeting Round " + meeting.getRoundNumber() + " (" + meeting.getBusinessId() + ")");
        followUpRepository.save(followUp);
    }

    private RelationshipMilestoneState getOrCreateState(Proposal proposal) {
        return stateRepository.findByProposalId(proposal.getId())
                .orElseGet(() -> persistenceHelper.getOrCreateStateRequiresNew(proposal));
    }

    private RelationshipMeeting loadMeeting(UUID proposalId, UUID meetingId) {
        return meetingRepository.findByIdAndProposalId(meetingId, proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Meeting not found for this proposal"));
    }

    private void assertActiveSafetyAndConsent(Proposal proposal) {
        UUID fromUserId = proposal.getFromProfile() != null && proposal.getFromProfile().getUserAccount() != null
                ? proposal.getFromProfile().getUserAccount().getId()
                : null;
        UUID toUserId = proposal.getToProfile() != null && proposal.getToProfile().getUserAccount() != null
                ? proposal.getToProfile().getUserAccount().getId()
                : null;
        if (fromUserId != null && toUserId != null && userSafetyService.isBlockedBetween(fromUserId, toUserId)) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_BLOCKED",
                    "This action cannot proceed because a safety block is active between these families."
            );
        }

        if (isPairConsentWithdrawn(proposal)) {
            throw new LifecycleConflictException(
                    "CONSENT_WITHDRAWN",
                    "This action is locked because family consent was withdrawn under Parda rules."
            );
        }
    }

    private void assertMeetingEligible(Proposal proposal) {
        if (proposal.getStatus() == null || ProposalTransitionPolicy.TERMINAL_STATUSES.contains(proposal.getStatus())) {
            throw new LifecycleConflictException(
                    "PROPOSAL_TERMINAL",
                    "Proposal is in terminal status " + proposal.getStatus() + " and cannot accept new meetings."
            );
        }
        if (proposal.getStatus() != ProposalStatus.ACCEPTED && proposal.getStatus() != ProposalStatus.MEETING_DISCUSSION) {
            throw new LifecycleConflictException(
                    "PROPOSAL_NOT_READY_FOR_MEETING",
                    "Proposal must be in MEETING_DISCUSSION or ACCEPTED before coordinating family discussions or meetings."
            );
        }
    }

    private void assertEngagementEligible(Proposal proposal) {
        if (proposal.getStatus() != ProposalStatus.ACCEPTED) {
            throw new LifecycleConflictException(
                    "ENGAGEMENT_REQUIRES_ACCEPTED_PROPOSAL",
                    "Engagement actions require an ACCEPTED formal proposal. Current status: " + proposal.getStatus()
            );
        }
    }

    private boolean isPairConsentWithdrawn(Proposal proposal) {
        if (proposal.getFromProfile() == null || proposal.getToProfile() == null) {
            return false;
        }
        return familyConsentService.isConsentWithdrawnForProfile(proposal.getFromProfile())
                || familyConsentService.isConsentWithdrawnForProfile(proposal.getToProfile())
                || familyConsentService.isConsentWithdrawnBetween(
                        proposal.getFromProfile().getId(),
                        proposal.getToProfile().getId()
                );
    }

    private boolean isPairBlocked(Proposal proposal) {
        UUID fromUserId = proposal.getFromProfile() != null && proposal.getFromProfile().getUserAccount() != null
                ? proposal.getFromProfile().getUserAccount().getId()
                : null;
        UUID toUserId = proposal.getToProfile() != null && proposal.getToProfile().getUserAccount() != null
                ? proposal.getToProfile().getUserAccount().getId()
                : null;
        return fromUserId != null && toUserId != null && userSafetyService.isBlockedBetween(fromUserId, toUserId);
    }

    private Proposal loadProposalForAdminView(UUID proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));
        permissionService.assertCanViewProposal(proposal);
        return proposal;
    }

    private Proposal loadProposalForAdminUpdate(UUID proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));
        permissionService.assertCanUpdateProposal(proposal);
        return proposal;
    }

    private UUID currentCustomerId() {
        if (!AuthUser.isCustomer()) {
            throw new AccessDeniedException("Customer authentication required");
        }
        return AuthUser.getCurrentUserId();
    }

    private ActorContext resolveCustomerContext(UUID requestOrProposalId) {
        UUID userId = currentCustomerId();
        Proposal proposal = resolveProposalForCustomer(requestOrProposalId, userId);
        return buildCustomerActorContext(proposal, userId);
    }

    private Proposal resolveProposalForCustomer(UUID requestOrProposalId, UUID userId) {
        Proposal proposal = proposalRepository.findById(requestOrProposalId)
                .orElseGet(() -> proposalRepository.findByRishtaRequestId(requestOrProposalId)
                        .orElseThrow(() -> new EntityNotFoundException("Proposal relationship not found")));
        UUID fromUserId = proposal.getFromProfile() != null && proposal.getFromProfile().getUserAccount() != null
                ? proposal.getFromProfile().getUserAccount().getId()
                : null;
        UUID toUserId = proposal.getToProfile() != null && proposal.getToProfile().getUserAccount() != null
                ? proposal.getToProfile().getUserAccount().getId()
                : null;
        if (!Objects.equals(userId, fromUserId) && !Objects.equals(userId, toUserId)) {
            throw new AccessDeniedException("You do not have access to this relationship.");
        }
        return proposal;
    }

    private ActorContext buildCustomerActorContext(Proposal proposal) {
        return buildCustomerActorContext(proposal, AuthUser.getCurrentUserId());
    }

    private ActorContext buildCustomerActorContext(Proposal proposal, UUID userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User account not found"));
        boolean isFrom = proposal.getFromProfile() != null
                && proposal.getFromProfile().getUserAccount() != null
                && Objects.equals(proposal.getFromProfile().getUserAccount().getId(), userId);
        RelationshipFamilySide side = isFrom ? RelationshipFamilySide.FROM_FAMILY : RelationshipFamilySide.TO_FAMILY;
        UserProfile actorProfile = isFrom ? proposal.getFromProfile() : proposal.getToProfile();
        String name = actorProfile != null && actorProfile.getCandidateFirstName() != null
                ? actorProfile.getCandidateFirstName().trim() + " Family"
                : "Family";
        return new ActorContext(false, LifecycleActorType.CUSTOMER, null, user, actorProfile, side, name);
    }

    private boolean isIdempotentReplay(UUID proposalId, String idempotencyKey) {
        return idempotencyKey != null
                && eventRepository.findByProposalIdAndIdempotencyKey(proposalId, idempotencyKey).isPresent();
    }

    private void appendEvent(
            Proposal proposal,
            RelationshipMeeting meeting,
            MilestoneCategory category,
            MilestoneEventType eventType,
            ActorContext ctx,
            String previousState,
            String newState,
            Instant eventDate,
            String timezone,
            String notes,
            String internalCrmNotes,
            FamilyConsentAuthorization auth,
            String idempotencyKey
    ) {
        RelationshipMilestoneEvent event = new RelationshipMilestoneEvent();
        event.setProposal(proposal);
        event.setMeeting(meeting);
        event.setCategory(category);
        event.setEventType(eventType);
        event.setActorType(ctx.actorType());
        event.setActorUser(ctx.user());
        event.setActorEmployee(ctx.employee());
        event.setActorProfile(ctx.actorProfile());
        event.setActorDisplayName(ctx.displayName());
        event.setPreviousState(previousState);
        event.setNewState(newState);
        event.setEventDate(eventDate);
        event.setTimezone(timezone);
        event.setNotes(notes);
        event.setInternalCrmNotes(internalCrmNotes);
        event.setConsentAuthorization(auth);
        event.setIdempotencyKey(idempotencyKey);
        eventRepository.save(event);
    }

    private void appendCrmTimeline(
            Proposal proposal,
            CrmTimelineEventType eventType,
            String title,
            String description,
            ActorContext ctx
    ) {
        CrmCase crmCase = proposal.getCrmCase();
        if (crmCase == null) {
            return;
        }
        proposalTimelineService.addProposalTimeline(crmCase, eventType, title, description, proposal);
    }

    private AdminRelationshipMilestoneResponse buildAdminResponse(Proposal proposal) {
        RelationshipMilestoneState state = stateRepository.findByProposalId(proposal.getId()).orElse(null);
        List<RelationshipMeeting> meetings = meetingRepository.findByProposalIdOrderByRoundNumberDesc(proposal.getId());
        RelationshipMeeting activeMeeting = resolveActiveMeeting(state, meetings);
        boolean consentWithdrawn = isPairConsentWithdrawn(proposal);
        boolean blocked = isPairBlocked(proposal);
        RelationshipStageResolver.ResolvedStage resolved = stageResolver.resolve(
                proposal, state, activeMeeting, consentWithdrawn, blocked, null
        );
        List<RelationshipMilestoneEvent> events = eventRepository.findByProposalIdOrderByCreatedAtDesc(proposal.getId());

        return AdminRelationshipMilestoneResponse.builder()
                .proposalId(proposal.getId())
                .proposalBusinessId(proposal.getBusinessId())
                .milestoneStateBusinessId(state != null ? state.getBusinessId() : null)
                .stateVersion(state != null ? state.getVersion() : null)
                .proposalStatus(proposal.getStatus())
                .sourceType(proposal.getSourceType() != null ? proposal.getSourceType().name() : null)
                .fromProfileId(proposal.getFromProfile() != null ? proposal.getFromProfile().getId() : null)
                .fromProfileBusinessId(proposal.getFromProfile() != null ? proposal.getFromProfile().getDisplayId() : null)
                .fromCandidateName(proposal.getFromProfile() != null ? proposal.getFromProfile().getCandidateFirstName() : null)
                .toProfileId(proposal.getToProfile() != null ? proposal.getToProfile().getId() : null)
                .toProfileBusinessId(proposal.getToProfile() != null ? proposal.getToProfile().getDisplayId() : null)
                .toCandidateName(proposal.getToProfile() != null ? proposal.getToProfile().getCandidateFirstName() : null)
                .overallStage(resolved.getOverallStage())
                .overallStageLabel(resolved.getAdminLabel())
                .nextRequiredAction(resolved.getNextRequiredAction())
                .nextRequiredFamilySide(resolved.getNextRequiredFamilySide())
                .engagementAllowed(resolved.isEngagementAllowed())
                .nikahAllowed(resolved.isNikahAllowed())
                .discussionState(state != null ? state.getDiscussionState() : DiscussionState.NOT_STARTED)
                .discussionStartedAt(state != null ? state.getDiscussionStartedAt() : null)
                .discussionUpdatedAt(state != null ? state.getDiscussionUpdatedAt() : null)
                .meetingState(state != null ? state.getMeetingState() : "NONE")
                .activeMeeting(activeMeeting != null ? toAdminMeetingResponse(activeMeeting) : null)
                .meetings(meetings.stream().map(this::toAdminMeetingResponse).toList())
                .engagementState(state != null ? state.getEngagementState() : EngagementState.NONE)
                .engagementProposedDate(state != null ? state.getEngagementProposedDate() : null)
                .engagementFixedDate(state != null ? state.getEngagementFixedDate() : null)
                .engagementCompletedAt(state != null ? state.getEngagementCompletedAt() : null)
                .engagementTimezone(state != null ? state.getEngagementTimezone() : "Asia/Kolkata")
                .engagementProposedByActorType(state != null ? state.getEngagementProposedByActorType() : null)
                .engagementFromConfirmed(state != null && state.isEngagementFromConfirmed())
                .engagementFromConfirmedAt(state != null ? state.getEngagementFromConfirmedAt() : null)
                .engagementFromActorType(state != null ? state.getEngagementFromActorType() : null)
                .engagementFromAuthorizationBusinessId(state != null && state.getEngagementFromAuthorization() != null
                        ? state.getEngagementFromAuthorization().getBusinessId()
                        : null)
                .engagementToConfirmed(state != null && state.isEngagementToConfirmed())
                .engagementToConfirmedAt(state != null ? state.getEngagementToConfirmedAt() : null)
                .engagementToActorType(state != null ? state.getEngagementToActorType() : null)
                .engagementToAuthorizationBusinessId(state != null && state.getEngagementToAuthorization() != null
                        ? state.getEngagementToAuthorization().getBusinessId()
                        : null)
                .engagementNotes(state != null ? state.getEngagementNotes() : null)
                .engagementCrmNotes(state != null ? state.getEngagementCrmNotes() : null)
                .engagementCancelReason(state != null ? state.getEngagementCancelReason() : null)
                .nikahState(state != null && state.getNikahState() != null ? state.getNikahState() : NikahState.NONE)
                .nikahProposedDate(state != null ? state.getNikahProposedDate() : null)
                .nikahFixedDate(state != null ? state.getNikahFixedDate() : null)
                .nikahCeremonyCompletedAt(state != null ? state.getNikahCeremonyCompletedAt() : null)
                .nikahTimezone(state != null && state.getNikahTimezone() != null ? state.getNikahTimezone() : "Asia/Kolkata")
                .nikahVenueOrInstructions(state != null ? state.getNikahVenueOrInstructions() : null)
                .nikahProposedByActorType(state != null ? state.getNikahProposedByActorType() : null)
                .nikahFromConfirmed(state != null && state.isNikahFromConfirmed())
                .nikahFromConfirmedAt(state != null ? state.getNikahFromConfirmedAt() : null)
                .nikahFromActorType(state != null ? state.getNikahFromActorType() : null)
                .nikahFromAuthorizationBusinessId(state != null && state.getNikahFromAuthorization() != null
                        ? state.getNikahFromAuthorization().getBusinessId()
                        : null)
                .nikahToConfirmed(state != null && state.isNikahToConfirmed())
                .nikahToConfirmedAt(state != null ? state.getNikahToConfirmedAt() : null)
                .nikahToActorType(state != null ? state.getNikahToActorType() : null)
                .nikahToAuthorizationBusinessId(state != null && state.getNikahToAuthorization() != null
                        ? state.getNikahToAuthorization().getBusinessId()
                        : null)
                .nikahNotes(state != null ? state.getNikahNotes() : null)
                .nikahCrmNotes(state != null ? state.getNikahCrmNotes() : null)
                .nikahCancelReason(state != null ? state.getNikahCancelReason() : null)
                .nikahCompletionReportedAt(state != null ? state.getNikahCompletionReportedAt() : null)
                .nikahCompletionReportedBySide(state != null ? state.getNikahCompletionReportedBySide() : null)
                .nikahCompletionReportedByActor(state != null ? state.getNikahCompletionReportedByActor() : null)
                .nikahCompletionFromConfirmed(state != null && state.isNikahCompletionFromConfirmed())
                .nikahCompletionToConfirmed(state != null && state.isNikahCompletionToConfirmed())
                .nikahCompletionReportSource(state != null ? state.getNikahCompletionReportSource() : null)
                .nikahCompletionReportRef(state != null ? state.getNikahCompletionReportRef() : null)
                .nikahVerificationStatus(state != null && state.getNikahVerificationStatus() != null
                        ? state.getNikahVerificationStatus()
                        : NikahVerificationStatus.NOT_REPORTED)
                .nikahVerifiedAt(state != null ? state.getNikahVerifiedAt() : null)
                .nikahVerifiedByEmployeeName(state != null && state.getNikahVerifiedByEmployee() != null
                        ? state.getNikahVerifiedByEmployee().getFullName()
                        : null)
                .nikahVerificationMethod(state != null ? state.getNikahVerificationMethod() : null)
                .nikahVerificationReference(state != null ? state.getNikahVerificationReference() : null)
                .nikahVerificationNotes(state != null ? state.getNikahVerificationNotes() : null)
                .verificationPolicyNote("Qabiltu milestone verification confirms internal family/CRM attestation only; it does not establish government marriage registration.")
                .relationshipOutcome(state != null && state.getRelationshipOutcome() != null
                        ? state.getRelationshipOutcome()
                        : RelationshipOutcome.ACTIVE)
                .outcomeBusinessId(state != null ? state.getOutcomeBusinessId() : null)
                .outcomeReason(state != null ? state.getOutcomeReason() : null)
                .outcomeCrmNotes(state != null ? state.getOutcomeCrmNotes() : null)
                .outcomeClosedAt(state != null ? state.getOutcomeClosedAt() : null)
                .outcomeClosedByActorType(state != null ? state.getOutcomeClosedByActorType() : null)
                .crmCaseClosedOnOutcome(state != null && state.isCrmCaseClosedOnOutcome())
                .crmCaseStatus(proposal.getCrmCase() != null && proposal.getCrmCase().getStatus() != null
                        ? proposal.getCrmCase().getStatus().name()
                        : null)
                .crmCaseStage(proposal.getCrmCase() != null && proposal.getCrmCase().getStage() != null
                        ? proposal.getCrmCase().getStage().name()
                        : null)
                .consentWithdrawn(consentWithdrawn)
                .blocked(blocked)
                .blockedReason(resolved.getBlockedReason())
                .allowedAdminActions(resolved.getAllowedAdminActions())
                .timeline(events.stream().map(this::toAdminEventResponse).toList())
                .build();
    }

    private CustomerRelationshipMilestoneResponse buildCustomerResponse(Proposal proposal, RelationshipFamilySide viewerSide) {
        RelationshipMilestoneState state = stateRepository.findByProposalId(proposal.getId()).orElse(null);
        List<RelationshipMeeting> meetings = meetingRepository.findByProposalIdOrderByRoundNumberDesc(proposal.getId());
        RelationshipMeeting activeMeeting = resolveActiveMeeting(state, meetings);
        boolean consentWithdrawn = isPairConsentWithdrawn(proposal);
        boolean blocked = isPairBlocked(proposal);
        boolean redactSensitive = consentWithdrawn || blocked;

        RelationshipStageResolver.ResolvedStage resolved = stageResolver.resolve(
                proposal, state, activeMeeting, consentWithdrawn, blocked, viewerSide
        );
        List<RelationshipMilestoneEvent> events = eventRepository.findByProposalIdOrderByCreatedAtDesc(proposal.getId());

        boolean viewerEngConfirmed = state != null && (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.isEngagementFromConfirmed()
                : state.isEngagementToConfirmed());
        Instant viewerEngAt = state != null ? (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.getEngagementFromConfirmedAt()
                : state.getEngagementToConfirmedAt()) : null;
        boolean partnerEngConfirmed = state != null && (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.isEngagementToConfirmed()
                : state.isEngagementFromConfirmed());
        Instant partnerEngAt = state != null ? (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.getEngagementToConfirmedAt()
                : state.getEngagementFromConfirmedAt()) : null;

        boolean viewerNikahConfirmed = state != null && (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.isNikahFromConfirmed()
                : state.isNikahToConfirmed());
        Instant viewerNikahAt = state != null ? (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.getNikahFromConfirmedAt()
                : state.getNikahToConfirmedAt()) : null;
        boolean partnerNikahConfirmed = state != null && (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.isNikahToConfirmed()
                : state.isNikahFromConfirmed());
        Instant partnerNikahAt = state != null ? (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.getNikahToConfirmedAt()
                : state.getNikahFromConfirmedAt()) : null;

        boolean viewerCompConfirmed = state != null && (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.isNikahCompletionFromConfirmed()
                : state.isNikahCompletionToConfirmed());
        boolean partnerCompConfirmed = state != null && (viewerSide == RelationshipFamilySide.FROM_FAMILY
                ? state.isNikahCompletionToConfirmed()
                : state.isNikahCompletionFromConfirmed());

        boolean redactNikah = redactSensitive
                || (state != null && (state.getRelationshipOutcome() == RelationshipOutcome.BROKEN_CANCELLED
                || state.getRelationshipOutcome() == RelationshipOutcome.WITHDRAWN_OR_CLOSED));

        String customerNextSide = mapNextSideForCustomer(resolved.getNextRequiredFamilySide(), viewerSide);
        String sourceChannel = proposal.getSourceType() != null && proposal.getSourceType() != ProposalSourceType.CUSTOMER_RISHTA
                ? "CRM_ASSISTED"
                : "SELF_SERVICE";

        return CustomerRelationshipMilestoneResponse.builder()
                .proposalId(proposal.getId())
                .proposalBusinessId(proposal.getBusinessId())
                .milestoneStateBusinessId(state != null ? state.getBusinessId() : null)
                .stateVersion(state != null ? state.getVersion() : null)
                .viewerFamilySide(viewerSide.name())
                .sourceChannel(sourceChannel)
                .overallStage(resolved.getOverallStage())
                .overallStageLabel(resolved.getCustomerLabel())
                .nextRequiredAction(resolved.getNextRequiredAction())
                .nextRequiredFamilySide(customerNextSide)
                .engagementAllowed(resolved.isEngagementAllowed())
                .nikahAllowed(resolved.isNikahAllowed())
                .discussionState(state != null ? state.getDiscussionState() : DiscussionState.NOT_STARTED)
                .discussionStartedAt(state != null ? state.getDiscussionStartedAt() : null)
                .discussionUpdatedAt(state != null ? state.getDiscussionUpdatedAt() : null)
                .meetingState(state != null ? state.getMeetingState() : "NONE")
                .activeMeeting(activeMeeting != null ? toCustomerMeetingResponse(activeMeeting, proposal, viewerSide, redactSensitive) : null)
                .meetings(meetings.stream().map(m -> toCustomerMeetingResponse(m, proposal, viewerSide, redactSensitive)).toList())
                .engagementState(state != null ? state.getEngagementState() : EngagementState.NONE)
                .engagementProposedDate(state != null ? state.getEngagementProposedDate() : null)
                .engagementFixedDate(state != null ? state.getEngagementFixedDate() : null)
                .engagementCompletedAt(state != null ? state.getEngagementCompletedAt() : null)
                .engagementTimezone(state != null ? state.getEngagementTimezone() : "Asia/Kolkata")
                .yourEngagementConfirmed(viewerEngConfirmed)
                .yourEngagementConfirmedAt(viewerEngAt)
                .partnerEngagementConfirmed(partnerEngConfirmed)
                .partnerEngagementConfirmedAt(partnerEngAt)
                .engagementNotes(redactSensitive ? null : (state != null ? state.getEngagementNotes() : null))
                .engagementCancelReason(state != null ? state.getEngagementCancelReason() : null)
                .nikahState(state != null && state.getNikahState() != null ? state.getNikahState() : NikahState.NONE)
                .nikahProposedDate(state != null ? state.getNikahProposedDate() : null)
                .nikahFixedDate(state != null ? state.getNikahFixedDate() : null)
                .nikahCeremonyCompletedAt(state != null ? state.getNikahCeremonyCompletedAt() : null)
                .nikahTimezone(state != null && state.getNikahTimezone() != null ? state.getNikahTimezone() : "Asia/Kolkata")
                .nikahVenueOrInstructions(redactNikah ? null : (state != null ? state.getNikahVenueOrInstructions() : null))
                .yourNikahConfirmed(viewerNikahConfirmed)
                .yourNikahConfirmedAt(viewerNikahAt)
                .partnerNikahConfirmed(partnerNikahConfirmed)
                .partnerNikahConfirmedAt(partnerNikahAt)
                .nikahNotes(redactNikah ? null : (state != null ? state.getNikahNotes() : null))
                .nikahCancelReason(state != null ? state.getNikahCancelReason() : null)
                .yourCompletionConfirmed(viewerCompConfirmed)
                .partnerCompletionConfirmed(partnerCompConfirmed)
                .nikahVerificationStatus(state != null && state.getNikahVerificationStatus() != null
                        ? state.getNikahVerificationStatus()
                        : NikahVerificationStatus.NOT_REPORTED)
                .verificationDisclaimer("Qabiltu milestone verification confirms family/CRM attestation only and does not establish legal or government marriage registration.")
                .relationshipOutcome(state != null && state.getRelationshipOutcome() != null
                        ? state.getRelationshipOutcome()
                        : RelationshipOutcome.ACTIVE)
                .outcomeBusinessId(state != null ? state.getOutcomeBusinessId() : null)
                .outcomeReason(state != null ? state.getOutcomeReason() : null)
                .outcomeClosedAt(state != null ? state.getOutcomeClosedAt() : null)
                .consentWithdrawn(consentWithdrawn)
                .blocked(blocked)
                .blockedReason(resolved.getBlockedReason())
                .allowedCustomerActions(resolved.getAllowedCustomerActions())
                .timeline(events.stream().map(e -> toCustomerEventResponse(e, proposal, viewerSide)).toList())
                .build();
    }

    private RelationshipMeeting resolveActiveMeeting(RelationshipMilestoneState state, List<RelationshipMeeting> meetings) {
        if (state != null && state.getActiveMeeting() != null) {
            return state.getActiveMeeting();
        }
        return meetings.isEmpty() ? null : meetings.get(0);
    }

    private AdminRelationshipMeetingResponse toAdminMeetingResponse(RelationshipMeeting m) {
        return AdminRelationshipMeetingResponse.builder()
                .id(m.getId())
                .businessId(m.getBusinessId())
                .proposalId(m.getProposal().getId())
                .roundNumber(m.getRoundNumber())
                .meetingType(m.getMeetingType())
                .status(m.getStatus())
                .scheduledAt(m.getScheduledAt())
                .timezone(m.getTimezone())
                .locationOrInstructions(m.getLocationOrInstructions())
                .proposedByActorType(m.getProposedByActorType())
                .proposedByProfileId(m.getProposedByProfile() != null ? m.getProposedByProfile().getId() : null)
                .fromConfirmed(m.isFromConfirmed())
                .fromConfirmedAt(m.getFromConfirmedAt())
                .fromConfirmedActorType(m.getFromConfirmedActorType())
                .fromAuthorizationBusinessId(m.getFromAuthorization() != null ? m.getFromAuthorization().getBusinessId() : null)
                .toConfirmed(m.isToConfirmed())
                .toConfirmedAt(m.getToConfirmedAt())
                .toConfirmedActorType(m.getToConfirmedActorType())
                .toAuthorizationBusinessId(m.getToAuthorization() != null ? m.getToAuthorization().getBusinessId() : null)
                .customerSummaryNotes(m.getCustomerSummaryNotes())
                .crmCoordinationNotes(m.getCrmCoordinationNotes())
                .outcome(m.getOutcome())
                .outcomeNotes(m.getOutcomeNotes())
                .rescheduledFromMeetingId(m.getRescheduledFromMeetingId())
                .cancelReason(m.getCancelReason())
                .completedAt(m.getCompletedAt())
                .cancelledAt(m.getCancelledAt())
                .createdAt(m.getCreatedAt())
                .updatedAt(m.getUpdatedAt())
                .build();
    }

    private CustomerRelationshipMeetingResponse toCustomerMeetingResponse(
            RelationshipMeeting m,
            Proposal proposal,
            RelationshipFamilySide viewerSide,
            boolean redactSensitive
    ) {
        boolean viewerConfirmed = viewerSide == RelationshipFamilySide.FROM_FAMILY ? m.isFromConfirmed() : m.isToConfirmed();
        Instant viewerAt = viewerSide == RelationshipFamilySide.FROM_FAMILY ? m.getFromConfirmedAt() : m.getToConfirmedAt();
        boolean partnerConfirmed = viewerSide == RelationshipFamilySide.FROM_FAMILY ? m.isToConfirmed() : m.isFromConfirmed();
        Instant partnerAt = viewerSide == RelationshipFamilySide.FROM_FAMILY ? m.getToConfirmedAt() : m.getFromConfirmedAt();

        return CustomerRelationshipMeetingResponse.builder()
                .id(m.getId())
                .businessId(m.getBusinessId())
                .roundNumber(m.getRoundNumber())
                .meetingType(m.getMeetingType())
                .status(m.getStatus())
                .scheduledAt(m.getScheduledAt())
                .timezone(m.getTimezone())
                .locationOrInstructions(redactSensitive ? null : m.getLocationOrInstructions())
                .proposedByLabel(resolveCustomerSafeActorLabel(m.getProposedByActorType(), m.getProposedByProfile(), proposal, viewerSide))
                .yourFamilyConfirmed(viewerConfirmed)
                .yourFamilyConfirmedAt(viewerAt)
                .partnerFamilyConfirmed(partnerConfirmed)
                .partnerFamilyConfirmedAt(partnerAt)
                .customerSummaryNotes(redactSensitive ? null : m.getCustomerSummaryNotes())
                .outcome(m.getOutcome())
                .outcomeNotes(m.getOutcomeNotes())
                .cancelReason(m.getCancelReason())
                .completedAt(m.getCompletedAt())
                .cancelledAt(m.getCancelledAt())
                .createdAt(m.getCreatedAt())
                .build();
    }

    private AdminRelationshipMilestoneEventResponse toAdminEventResponse(RelationshipMilestoneEvent e) {
        return AdminRelationshipMilestoneEventResponse.builder()
                .id(e.getId())
                .businessId(e.getBusinessId())
                .meetingId(e.getMeeting() != null ? e.getMeeting().getId() : null)
                .meetingBusinessId(e.getMeeting() != null ? e.getMeeting().getBusinessId() : null)
                .category(e.getCategory())
                .eventType(e.getEventType())
                .actorType(e.getActorType())
                .actorUserId(e.getActorUser() != null ? e.getActorUser().getId() : null)
                .actorEmployeeId(e.getActorEmployee() != null ? e.getActorEmployee().getId() : null)
                .actorProfileId(e.getActorProfile() != null ? e.getActorProfile().getId() : null)
                .actorDisplayName(e.getActorDisplayName())
                .previousState(e.getPreviousState())
                .newState(e.getNewState())
                .eventDate(e.getEventDate())
                .timezone(e.getTimezone())
                .notes(e.getNotes())
                .internalCrmNotes(e.getInternalCrmNotes())
                .consentAuthorizationBusinessId(e.getConsentAuthorization() != null ? e.getConsentAuthorization().getBusinessId() : null)
                .createdAt(e.getCreatedAt())
                .build();
    }

    private CustomerRelationshipMilestoneEventResponse toCustomerEventResponse(
            RelationshipMilestoneEvent e,
            Proposal proposal,
            RelationshipFamilySide viewerSide
    ) {
        return CustomerRelationshipMilestoneEventResponse.builder()
                .id(e.getId())
                .businessId(e.getBusinessId())
                .meetingId(e.getMeeting() != null ? e.getMeeting().getId() : null)
                .meetingBusinessId(e.getMeeting() != null ? e.getMeeting().getBusinessId() : null)
                .category(e.getCategory())
                .eventType(e.getEventType())
                .actorLabel(resolveCustomerSafeActorLabel(e.getActorType(), e.getActorProfile(), proposal, viewerSide))
                .previousState(e.getPreviousState())
                .newState(e.getNewState())
                .eventDate(e.getEventDate())
                .timezone(e.getTimezone())
                .notes(e.getNotes())
                .createdAt(e.getCreatedAt())
                .build();
    }

    private String resolveCustomerSafeActorLabel(
            LifecycleActorType actorType,
            UserProfile actorProfile,
            Proposal proposal,
            RelationshipFamilySide viewerSide
    ) {
        if (actorType == LifecycleActorType.EMPLOYEE) {
            return "Qabiltu Matchmaking Advisor";
        }
        if (actorType == LifecycleActorType.SYSTEM || actorType == null) {
            return "System";
        }
        if (actorProfile != null && proposal != null) {
            RelationshipFamilySide actorSide = proposal.getFromProfile() != null
                    && Objects.equals(actorProfile.getId(), proposal.getFromProfile().getId())
                    ? RelationshipFamilySide.FROM_FAMILY
                    : RelationshipFamilySide.TO_FAMILY;
            return actorSide == viewerSide ? "Your Family" : "Partner Family";
        }
        return "Family";
    }

    private String mapNextSideForCustomer(String rawSide, RelationshipFamilySide viewerSide) {
        if (rawSide == null || viewerSide == null) {
            return rawSide;
        }
        if ("FROM_FAMILY".equals(rawSide)) {
            return viewerSide == RelationshipFamilySide.FROM_FAMILY ? "YOUR_FAMILY" : "PARTNER_FAMILY";
        }
        if ("TO_FAMILY".equals(rawSide)) {
            return viewerSide == RelationshipFamilySide.TO_FAMILY ? "YOUR_FAMILY" : "PARTNER_FAMILY";
        }
        return rawSide;
    }

    private ParentRelation parseGuardianRelation(String raw) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) {
            return null;
        }
        try {
            return ParentRelation.valueOf(trimmed.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid guardian relation: " + trimmed);
        }
    }

    private String normalizeTimezone(String raw) {
        String trimmed = trimToNull(raw);
        return trimmed != null ? trimmed : "Asia/Kolkata";
    }

    private String appendLine(String existing, String addition) {
        String clean = trimToNull(addition);
        if (clean == null) return existing;
        if (existing == null || existing.isBlank()) return clean;
        return existing + "\n" + clean;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
