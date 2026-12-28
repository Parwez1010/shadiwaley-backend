package com.shadiwaley.server.crm.recommendation.application.service;

import com.shadiwaley.server.crm.domain.CrmFollowUpChannel;
import com.shadiwaley.server.crm.domain.CrmFollowUpStatus;
import com.shadiwaley.server.crm.domain.CrmNoteType;
import com.shadiwaley.server.crm.domain.CrmTimelineEventType;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCaseNote;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCaseTimeline;
import com.shadiwaley.server.crm.infrastructure.entity.CrmFollowUp;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseNoteRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseTimelineRepository;
import com.shadiwaley.server.crm.infrastructure.repository.CrmFollowUpRepository;
import com.shadiwaley.server.crm.recommendation.domain.*;
import com.shadiwaley.server.crm.recommendation.dto.*;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendationEvent;
import com.shadiwaley.server.crm.recommendation.infrastructure.repository.CrmMatchRecommendationEventRepository;
import com.shadiwaley.server.crm.recommendation.infrastructure.repository.CrmMatchRecommendationRepository;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.application.service.ProposalDispatchService;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.dto.request.SendProposalRequest;
import com.shadiwaley.server.proposal.dto.response.ProposalResponse;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class CrmRecommendationService {

    private final CrmMatchRecommendationRepository recommendationRepository;
    private final CrmMatchRecommendationEventRepository eventRepository;
    private final UserProfileRepository userProfileRepository;
    private final CrmCaseRepository crmCaseRepository;
    private final CrmFollowUpRepository crmFollowUpRepository;
    private final CrmCaseNoteRepository crmCaseNoteRepository;
    private final CrmCaseTimelineRepository crmCaseTimelineRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final ProposalRepository proposalRepository;
    private final RishtaRequestRepository rishtaRequestRepository;

    private final RecommendationLifecycleManager lifecycleManager;
    private final RecommendationPrivacyConsentService privacyConsentService;
    private final RecommendationPermissionValidator permissionValidator;
    private final RecommendationMessageBuilder messageBuilder;
    private final RecommendationCardGeneratorService cardGeneratorService;
    private final ProposalDispatchService proposalDispatchService;
    private final MutualInterestService mutualInterestService;

    public CrmRecommendationService(
            CrmMatchRecommendationRepository recommendationRepository,
            CrmMatchRecommendationEventRepository eventRepository,
            UserProfileRepository userProfileRepository,
            CrmCaseRepository crmCaseRepository,
            CrmFollowUpRepository crmFollowUpRepository,
            CrmCaseNoteRepository crmCaseNoteRepository,
            CrmCaseTimelineRepository crmCaseTimelineRepository,
            ParentProfileRepository parentProfileRepository,
            ProposalRepository proposalRepository,
            RishtaRequestRepository rishtaRequestRepository,
            RecommendationLifecycleManager lifecycleManager,
            RecommendationPrivacyConsentService privacyConsentService,
            RecommendationPermissionValidator permissionValidator,
            RecommendationMessageBuilder messageBuilder,
            RecommendationCardGeneratorService cardGeneratorService,
            ProposalDispatchService proposalDispatchService
    ) {
        this(
                recommendationRepository,
                eventRepository,
                userProfileRepository,
                crmCaseRepository,
                crmFollowUpRepository,
                crmCaseNoteRepository,
                crmCaseTimelineRepository,
                parentProfileRepository,
                proposalRepository,
                rishtaRequestRepository,
                lifecycleManager,
                privacyConsentService,
                permissionValidator,
                messageBuilder,
                cardGeneratorService,
                proposalDispatchService,
                null
        );
    }

    @Autowired
    public CrmRecommendationService(
            CrmMatchRecommendationRepository recommendationRepository,
            CrmMatchRecommendationEventRepository eventRepository,
            UserProfileRepository userProfileRepository,
            CrmCaseRepository crmCaseRepository,
            CrmFollowUpRepository crmFollowUpRepository,
            CrmCaseNoteRepository crmCaseNoteRepository,
            CrmCaseTimelineRepository crmCaseTimelineRepository,
            ParentProfileRepository parentProfileRepository,
            ProposalRepository proposalRepository,
            RishtaRequestRepository rishtaRequestRepository,
            RecommendationLifecycleManager lifecycleManager,
            RecommendationPrivacyConsentService privacyConsentService,
            RecommendationPermissionValidator permissionValidator,
            RecommendationMessageBuilder messageBuilder,
            RecommendationCardGeneratorService cardGeneratorService,
            ProposalDispatchService proposalDispatchService,
            MutualInterestService mutualInterestService
    ) {
        this.recommendationRepository = recommendationRepository;
        this.eventRepository = eventRepository;
        this.userProfileRepository = userProfileRepository;
        this.crmCaseRepository = crmCaseRepository;
        this.crmFollowUpRepository = crmFollowUpRepository;
        this.crmCaseNoteRepository = crmCaseNoteRepository;
        this.crmCaseTimelineRepository = crmCaseTimelineRepository;
        this.parentProfileRepository = parentProfileRepository;
        this.proposalRepository = proposalRepository;
        this.rishtaRequestRepository = rishtaRequestRepository;
        this.lifecycleManager = lifecycleManager;
        this.privacyConsentService = privacyConsentService;
        this.permissionValidator = permissionValidator;
        this.messageBuilder = messageBuilder;
        this.cardGeneratorService = cardGeneratorService;
        this.proposalDispatchService = proposalDispatchService;
        this.mutualInterestService = mutualInterestService;
    }

    @Transactional
    public RecommendationPreparationResponse prepareRecommendation(PrepareRecommendationRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Prepare recommendation request must not be null");
        }

        UserProfile customerProfile = userProfileRepository.findById(request.getCustomerProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Customer profile not found with ID: " + request.getCustomerProfileId()));

        UserProfile candidateProfile = userProfileRepository.findById(request.getCandidateProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Candidate profile not found with ID: " + request.getCandidateProfileId()));

        CrmCase crmCase = null;
        if (request.getCrmCaseId() != null) {
            crmCase = crmCaseRepository.findById(request.getCrmCaseId())
                    .orElseThrow(() -> new EntityNotFoundException("CRM case not found with ID: " + request.getCrmCaseId()));
        } else if (customerProfile.getUserAccount() != null) {
            crmCase = crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(customerProfile.getUserAccount().getId())
                    .orElse(null);
        }

        // 1. Validate CRM permissions and customer-case assignment
        permissionValidator.assertCanAccessCustomerAndCase(customerProfile, crmCase);

        // 2. Validate bilateral eligibility, safety blocks and account statuses
        privacyConsentService.validateCandidateEligibility(customerProfile, candidateProfile);

        // 3. Look up or initialize canonical recommendation
        CrmMatchRecommendation recommendation = recommendationRepository
                .findByCustomerProfileIdAndCandidateProfileIdWithProfiles(customerProfile.getId(), candidateProfile.getId())
                .orElse(null);

        // Early check for idempotent replay of already prepared message
        if (recommendation != null && request.getIdempotencyKey() != null) {
            Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                    .findByRecommendationIdAndIdempotencyKey(recommendation.getId(), request.getIdempotencyKey());
            if (existingEvent.isPresent() && existingEvent.get().getEventType() == RecommendationEventType.MESSAGE_PREPARED) {
                return toPreparationResponse(recommendation, candidateProfile, existingEvent.get());
            }
        }

        RecommendationStatus previousStatus = null;
        if (recommendation != null) {
            previousStatus = recommendation.getCurrentStatus();

            // Formal workflow guard: cannot reopen formal-linked recommendations
            lifecycleManager.validateFormalLinkedGuard(recommendation, RecommendationStatus.PREPARED, RecommendationEventType.MESSAGE_PREPARED);

            if (recommendation.getCurrentStatus() == RecommendationStatus.PREPARED) {
                // Already in PREPARED state: refreshing draft will create a fresh shareAttemptId and message snapshot
            } else if (lifecycleManager.canReshareRecommendation(recommendation)) {
                // Status is NOT_INTERESTED or CLOSED; transition to PREPARED
                recommendation.setCurrentStatus(RecommendationStatus.PREPARED);
            } else {
                throw new IllegalStateException(lifecycleManager.getReshareBlockReasonForRecommendation(recommendation));
            }
        } else {
            recommendation = new CrmMatchRecommendation();
            recommendation.setCustomerProfile(customerProfile);
            recommendation.setCandidateProfile(candidateProfile);
            recommendation.setCrmCase(crmCase);
            recommendation.setCurrentStatus(RecommendationStatus.PREPARED);
            recommendation.setShareCount(0);
        }

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();
        recommendation.setLatestActivityAt(now);
        if (crmCase != null) {
            recommendation.setCrmCase(crmCase);
        }
        if (currentEmployee != null) {
            recommendation.setAssignedEmployee(currentEmployee);
        }

        // Save recommendation with concurrent creation handling
        try {
            recommendation = recommendationRepository.saveAndFlush(recommendation);
        } catch (DataIntegrityViolationException dive) {
            recommendation = recommendationRepository
                    .findByCustomerProfileIdAndCandidateProfileIdWithProfiles(customerProfile.getId(), candidateProfile.getId())
                    .orElseThrow(() -> dive);
        }

        // 4. Extract privacy-safe candidate card data
        PrivacySafeCandidateCardData cardData = privacyConsentService.extractPrivacySafeCardData(customerProfile, candidateProfile);

        // 5. Build server-authoritative privacy-safe WhatsApp message
        String preparedMessage = messageBuilder.buildMessage(cardData, request.getCustomIntroduction());

        // 6. Generate unique shareAttemptId and record preparation event
        UUID shareAttemptId = UUID.randomUUID();

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(recommendation);
        event.setEventType(RecommendationEventType.MESSAGE_PREPARED);
        event.setShareAttemptId(shareAttemptId);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(previousStatus);
        event.setNewStatus(RecommendationStatus.PREPARED);
        event.setMessageSnapshot(preparedMessage);
        event.setIdempotencyKey(request.getIdempotencyKey());
        event.setMetadataJson(String.format(
                "{\"channel\":\"WHATSAPP_MANUAL\",\"photoAuthorized\":%b,\"shareAttemptId\":\"%s\"}",
                cardData.isPhotoAuthorized(), shareAttemptId
        ));

        try {
            event = eventRepository.save(event);
        } catch (DataIntegrityViolationException dive) {
            if (request.getIdempotencyKey() != null) {
                Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                        .findByRecommendationIdAndIdempotencyKey(recommendation.getId(), request.getIdempotencyKey());
                if (existingEvent.isPresent() && existingEvent.get().getEventType() == RecommendationEventType.MESSAGE_PREPARED) {
                    return toPreparationResponse(recommendation, candidateProfile, existingEvent.get(), cardData);
                }
            }
            throw dive;
        }

        return toPreparationResponse(recommendation, candidateProfile, event, cardData);
    }

    @Transactional
    public ConfirmManualSendResponse confirmManualSend(UUID recommendationId, ConfirmManualSendRequest request) {
        if (recommendationId == null || request == null || request.getShareAttemptId() == null) {
            throw new IllegalArgumentException("recommendationId and shareAttemptId are required");
        }

        recommendationRepository.lockForShareConfirmation(recommendationId);
        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        // 1. Authorize CRM access
        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());

        // 2. Re-validate eligibility and safety blocks
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        // 3. Find matching preparation event
        CrmMatchRecommendationEvent preparedEvent = eventRepository
                .findTopByRecommendationIdAndShareAttemptIdAndEventTypeOrderByEventTimestampDesc(
                        rec.getId(),
                        request.getShareAttemptId(),
                        RecommendationEventType.MESSAGE_PREPARED
                )
                .orElseThrow(() -> new IllegalArgumentException("No matching preparation found for share attempt ID: " + request.getShareAttemptId()));

        // 4. Idempotency and duplicate confirmation protection
        if (request.getIdempotencyKey() != null) {
            Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                    .findByRecommendationIdAndIdempotencyKey(rec.getId(), request.getIdempotencyKey());
            if (existingEvent.isPresent() && existingEvent.get().getEventType() == RecommendationEventType.MANUAL_SEND_CONFIRMED) {
                return toConfirmSendResponse(rec, existingEvent.get(), null);
            }
        }

        Optional<CrmMatchRecommendationEvent> alreadyConfirmed = eventRepository
                .findTopByRecommendationIdAndShareAttemptIdAndEventTypeOrderByEventTimestampDesc(
                        rec.getId(),
                        request.getShareAttemptId(),
                        RecommendationEventType.MANUAL_SEND_CONFIRMED
                );
        if (alreadyConfirmed.isPresent()) {
            return toConfirmSendResponse(rec, alreadyConfirmed.get(), null);
        }

        // Phase 2 Hardening: Verify that this shareAttemptId is the latest prepared attempt
        Optional<CrmMatchRecommendationEvent> latestPrepared = eventRepository
                .findTopByRecommendationIdAndEventTypeOrderByEventTimestampDesc(
                        rec.getId(),
                        RecommendationEventType.MESSAGE_PREPARED
                );
        if (latestPrepared.isPresent() && !latestPrepared.get().getShareAttemptId().equals(request.getShareAttemptId())) {
            throw new IllegalStateException("The specified shareAttemptId is outdated. A newer preparation (" +
                    latestPrepared.get().getShareAttemptId() + ") exists for this recommendation.");
        }

        // 5. Validate lifecycle transitions and formal workflow guards
        lifecycleManager.validateFormalLinkedGuard(rec, RecommendationStatus.AWAITING_FEEDBACK, RecommendationEventType.MANUAL_SEND_CONFIRMED);
        lifecycleManager.validateTransition(rec.getCurrentStatus(), RecommendationStatus.AWAITING_FEEDBACK, RecommendationEventType.MANUAL_SEND_CONFIRMED);

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();

        // 6. Update recommendation aggregate
        RecommendationStatus prevStatus = rec.getCurrentStatus();
        rec.setCurrentStatus(RecommendationStatus.AWAITING_FEEDBACK);
        rec.setShareCount(rec.getShareCount() + 1);
        if (rec.getFirstSharedAt() == null) {
            rec.setFirstSharedAt(now);
        }
        rec.setLastSharedAt(now);
        rec.setLatestActivityAt(now);
        if (currentEmployee != null) {
            rec.setAssignedEmployee(currentEmployee);
        }
        rec = recommendationRepository.saveAndFlush(rec);
        syncMutualPairSafely(rec);

        // 7. Append MANUAL_SEND_CONFIRMED event
        String snapshot = request.getConfirmedMessageSnapshot() != null && !request.getConfirmedMessageSnapshot().isBlank()
                ? request.getConfirmedMessageSnapshot()
                : preparedEvent.getMessageSnapshot();

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.MANUAL_SEND_CONFIRMED);
        event.setShareAttemptId(request.getShareAttemptId());
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(prevStatus);
        event.setNewStatus(RecommendationStatus.AWAITING_FEEDBACK);
        event.setMessageSnapshot(snapshot);
        event.setInternalNotes(request.getInternalNotes());
        event.setIdempotencyKey(request.getIdempotencyKey());
        event.setMetadataJson("{\"channel\":\"WHATSAPP_MANUAL\",\"dispatch_mode\":\"MANUAL_COPIED\",\"self_reported\":true}");

        event = eventRepository.save(event);

        // 8. Create scheduled follow-up task (correlated to this recommendation)
        Instant followUpDue = now.plus(48, ChronoUnit.HOURS);
        UUID followUpId = null;

        CrmCase targetCase = rec.getCrmCase() != null ? rec.getCrmCase()
                : (rec.getCustomerProfile().getUserAccount() != null
                ? crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(rec.getCustomerProfile().getUserAccount().getId()).orElse(null)
                : null);

        if (targetCase != null) {
            String purpose = "[REC:" + rec.getId() + "] Follow up on manual WhatsApp recommendation for candidate "
                    + rec.getCandidateProfile().getDisplayId();
            CrmFollowUp followUp = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(targetCase.getId(), CrmFollowUpStatus.SCHEDULED)
                    .stream()
                    .filter(task -> recIdMatchesFeedback(task, recommendationId, purpose))
                    .findFirst()
                    .orElseGet(CrmFollowUp::new);
            followUp.setCrmCase(targetCase);
            followUp.setAssignedEmployee(currentEmployee != null ? currentEmployee : targetCase.getAssignedEmployee());
            followUp.setScheduledAt(followUpDue);
            followUp.setStatus(CrmFollowUpStatus.SCHEDULED);
            followUp.setChannel(CrmFollowUpChannel.WHATSAPP);
            followUp.setPurpose(purpose);
            followUp.setRecommendationFeedbackId(recommendationId);
            followUp = crmFollowUpRepository.save(followUp);
            followUpId = followUp.getId();

            targetCase.setNextFollowUpAt(followUpDue);
            updateCaseNextFollowUp(targetCase);
        }

        return toConfirmSendResponse(rec, event, followUpId, followUpDue);
    }

    private boolean recIdMatchesFeedback(CrmFollowUp task, UUID recommendationId, String originalPurpose) {
        return recommendationId.equals(task.getRecommendationFeedbackId())
                || task.getRecommendationFeedbackId() == null && originalPurpose.equals(task.getPurpose());
    }

    @Transactional
    public RecordFeedbackResponse recordCustomerFeedback(UUID recommendationId, RecordFeedbackRequest request) {
        if (recommendationId == null || request == null) {
            throw new IllegalArgumentException("recommendationId and request are required");
        }
        if (request.getFeedbackCategory() == null) {
            throw new IllegalArgumentException("feedbackCategory is required");
        }
        if (request.getFeedbackCategory() == RecommendationFeedbackCategory.NO_RESPONSE) {
            throw new IllegalArgumentException("NO_RESPONSE is an operational outcome, not customer feedback. Use logInteraction or completeRecommendationFollowUp instead.");
        }
        if (request.getFeedbackCategory() == RecommendationFeedbackCategory.NOT_INTERESTED && request.getRejectionReason() == null) {
            throw new IllegalArgumentException("rejectionReason is required when feedback is NOT_INTERESTED");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        if (rec.getCurrentStatus() == RecommendationStatus.PREPARED) {
            throw new IllegalStateException("Cannot record customer feedback for a recommendation that has not yet been sent (current status is PREPARED).");
        }

        // Idempotency check
        if (request.getIdempotencyKey() != null) {
            Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                    .findByRecommendationIdAndIdempotencyKey(rec.getId(), request.getIdempotencyKey());
            if (existingEvent.isPresent() && existingEvent.get().getEventType() == RecommendationEventType.FEEDBACK_RECORDED) {
                return toRecordFeedbackResponse(rec, existingEvent.get());
            }
        }

        RecommendationStatus targetStatus = switch (request.getFeedbackCategory()) {
            case INTERESTED -> RecommendationStatus.INTERESTED;
            case NOT_INTERESTED -> RecommendationStatus.NOT_INTERESTED;
            case MAYBE -> RecommendationStatus.MAYBE;
            case NEED_MORE_INFO -> RecommendationStatus.NEED_MORE_INFO;
            default -> throw new IllegalArgumentException("Unsupported feedback category: " + request.getFeedbackCategory());
        };

        lifecycleManager.validateFormalLinkedGuard(rec, targetStatus, RecommendationEventType.FEEDBACK_RECORDED);
        lifecycleManager.validateTransition(rec.getCurrentStatus(), targetStatus, RecommendationEventType.FEEDBACK_RECORDED);

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();
        RecommendationStatus previousStatus = rec.getCurrentStatus();

        rec.setCurrentStatus(targetStatus);
        rec.setLastFeedbackAt(now);
        rec.setLatestActivityAt(now);
        if (currentEmployee != null) {
            rec.setAssignedEmployee(currentEmployee);
        }

        if (targetStatus == RecommendationStatus.NOT_INTERESTED) {
            rec.setLastRejectionReason(request.getRejectionReason());
            rec.setLastRejectionNotes(request.getRejectionNotes());
        }

        rec = recommendationRepository.saveAndFlush(rec);
        syncMutualPairSafely(rec);

        UUID shareAttemptId = request.getShareAttemptId();
        if (shareAttemptId == null) {
            shareAttemptId = eventRepository
                    .findTopByRecommendationIdAndEventTypeOrderByEventTimestampDesc(rec.getId(), RecommendationEventType.MANUAL_SEND_CONFIRMED)
                    .map(CrmMatchRecommendationEvent::getShareAttemptId)
                    .orElse(rec.getId());
        }

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.FEEDBACK_RECORDED);
        event.setShareAttemptId(shareAttemptId);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(previousStatus);
        event.setNewStatus(targetStatus);
        event.setFeedbackCategory(request.getFeedbackCategory());
        event.setStructuredRejectionReason(request.getRejectionReason());
        event.setInternalNotes(request.getInternalNotes() != null ? request.getInternalNotes() : request.getRejectionNotes());
        event.setIdempotencyKey(request.getIdempotencyKey());
        event.setMetadataJson(String.format(
                "{\"feedbackCategory\":\"%s\",\"rejectionReason\":%s,\"notes\":%s}",
                request.getFeedbackCategory().name(),
                request.getRejectionReason() != null ? "\"" + request.getRejectionReason().name() + "\"" : "null",
                request.getRejectionNotes() != null ? "\"" + escapeJson(request.getRejectionNotes()) + "\"" : "null"
        ));
        event = eventRepository.save(event);

        final String candidateDisplayId = rec.getCandidateProfile().getDisplayId();
        final CrmMatchRecommendation targetRec = rec;

        // Follow-up task management and CRM case sync (strictly isolated to this recommendation)
        CrmCase crmCase = rec.getCrmCase();
        if (crmCase == null && rec.getCustomerProfile().getUserAccount() != null) {
            crmCase = crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(rec.getCustomerProfile().getUserAccount().getId()).orElse(null);
        }

        if (crmCase != null) {
            List<CrmFollowUp> pendingFollowUps = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(crmCase.getId(), CrmFollowUpStatus.SCHEDULED);

            if (targetStatus == RecommendationStatus.INTERESTED) {
                for (CrmFollowUp fu : pendingFollowUps) {
                    if (isFollowUpCorrelatedToRecommendation(fu, rec)) {
                        fu.setStatus(CrmFollowUpStatus.COMPLETED);
                        fu.setCompletedAt(now);
                        fu.setOutcome("Customer interested in candidate " + candidateDisplayId);
                        crmFollowUpRepository.save(fu);
                    }
                }
                updateCaseNextFollowUp(crmCase);
            } else if (targetStatus == RecommendationStatus.NOT_INTERESTED) {
                for (CrmFollowUp fu : pendingFollowUps) {
                    if (isFollowUpCorrelatedToRecommendation(fu, rec)) {
                        fu.setStatus(CrmFollowUpStatus.COMPLETED);
                        fu.setCompletedAt(now);
                        fu.setOutcome("Customer rejected candidate " + candidateDisplayId + ": " + request.getRejectionReason());
                        crmFollowUpRepository.save(fu);
                    }
                }
                updateCaseNextFollowUp(crmCase);
            } else if (targetStatus == RecommendationStatus.MAYBE) {
                int rescheduleHours = (request.getFollowUpRescheduleHours() != null && request.getFollowUpRescheduleHours() > 0)
                        ? request.getFollowUpRescheduleHours()
                        : 72;
                Instant nextDue = now.plus(rescheduleHours, ChronoUnit.HOURS);

                CrmFollowUp candidateFollowUp = pendingFollowUps.stream()
                        .filter(fu -> isFollowUpCorrelatedToRecommendation(fu, targetRec))
                        .findFirst()
                        .orElse(null);

                if (candidateFollowUp != null) {
                    candidateFollowUp.setScheduledAt(nextDue);
                    candidateFollowUp.setPurpose(candidateFollowUp.getPurpose().startsWith("[REC:") ? candidateFollowUp.getPurpose()
                            : "[REC:" + rec.getId() + "] Re-evaluate feedback (MAYBE) for candidate " + candidateDisplayId);
                    crmFollowUpRepository.save(candidateFollowUp);
                } else {
                    CrmFollowUp newFu = new CrmFollowUp();
                    newFu.setCrmCase(crmCase);
                    newFu.setAssignedEmployee(currentEmployee != null ? currentEmployee : crmCase.getAssignedEmployee());
                    newFu.setScheduledAt(nextDue);
                    newFu.setStatus(CrmFollowUpStatus.SCHEDULED);
                    newFu.setChannel(CrmFollowUpChannel.PHONE);
                    newFu.setPurpose("[REC:" + rec.getId() + "] Re-evaluate feedback (MAYBE) for candidate " + candidateDisplayId);
                    crmFollowUpRepository.save(newFu);
                }
                updateCaseNextFollowUp(crmCase);
            } else if (targetStatus == RecommendationStatus.NEED_MORE_INFO) {
                for (CrmFollowUp fu : pendingFollowUps) {
                    if (isFollowUpCorrelatedToRecommendation(fu, rec)) {
                        fu.setStatus(CrmFollowUpStatus.COMPLETED);
                        fu.setCompletedAt(now);
                        fu.setOutcome("Customer requested more information");
                        crmFollowUpRepository.save(fu);
                    }
                }
                Instant nextDue = now.plus(24, ChronoUnit.HOURS);
                CrmFollowUp infoFu = new CrmFollowUp();
                infoFu.setCrmCase(crmCase);
                infoFu.setAssignedEmployee(currentEmployee != null ? currentEmployee : crmCase.getAssignedEmployee());
                infoFu.setScheduledAt(nextDue);
                infoFu.setStatus(CrmFollowUpStatus.SCHEDULED);
                infoFu.setChannel(CrmFollowUpChannel.PHONE);
                infoFu.setPurpose("[REC:" + rec.getId() + "] Resolve requested information for candidate " + candidateDisplayId);
                crmFollowUpRepository.save(infoFu);

                updateCaseNextFollowUp(crmCase);
            }

            // Sync CrmCaseNote
            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(crmCase);
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(CrmNoteType.FAMILY_FEEDBACK);
            caseNote.setNote(String.format("Recommendation feedback for %s: %s%s%s",
                    candidateDisplayId,
                    request.getFeedbackCategory().name(),
                    request.getRejectionReason() != null ? " (" + request.getRejectionReason().name() + ")" : "",
                    request.getRejectionNotes() != null ? " - " + request.getRejectionNotes() : ""
            ));
            crmCaseNoteRepository.save(caseNote);

            // Sync CrmCaseTimeline
            CrmCaseTimeline caseTimeline = new CrmCaseTimeline();
            caseTimeline.setCrmCase(crmCase);
            caseTimeline.setEventType(CrmTimelineEventType.PIPELINE_NOTE_ADDED);
            caseTimeline.setTitle("Recommendation Feedback: " + request.getFeedbackCategory().name());
            caseTimeline.setDescription("Recorded feedback for candidate " + candidateDisplayId);
            caseTimeline.setActorEmployee(currentEmployee);
            caseTimeline.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
            crmCaseTimelineRepository.save(caseTimeline);
        }

        return toRecordFeedbackResponse(rec, event);
    }

    @Transactional
    public LogInteractionResponse logInteraction(UUID recommendationId, LogInteractionRequest request) {
        if (recommendationId == null || request == null || request.getEventType() == null) {
            throw new IllegalArgumentException("recommendationId, request and eventType are required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        RecommendationEventType type = request.getEventType();
        if (type != RecommendationEventType.CALL_LOGGED
                && type != RecommendationEventType.WHATSAPP_NOTE_ADDED
                && type != RecommendationEventType.MORE_INFO_REQUESTED
                && type != RecommendationEventType.MORE_PHOTOS_REQUESTED
                && type != RecommendationEventType.INFORMATION_SHARED
                && type != RecommendationEventType.ADDITIONAL_MEDIA_SHARED
                && type != RecommendationEventType.FOLLOW_UP_SCHEDULED
                && type != RecommendationEventType.FOLLOW_UP_COMPLETED) {
            throw new IllegalArgumentException("Unsupported interaction event type: " + type);
        }

        // Idempotency check
        if (request.getIdempotencyKey() != null) {
            Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                    .findByRecommendationIdAndIdempotencyKey(rec.getId(), request.getIdempotencyKey());
            if (existingEvent.isPresent()) {
                return toLogInteractionResponse(existingEvent.get(), rec);
            }
        }

        // Additional media sharing photo authorization check
        if (type == RecommendationEventType.ADDITIONAL_MEDIA_SHARED) {
            PrivacySafeCandidateCardData cardData = privacyConsentService.extractPrivacySafeCardData(
                    rec.getCustomerProfile(),
                    rec.getCandidateProfile()
            );
            if (!cardData.isPhotoAuthorized()) {
                throw new IllegalStateException("Cannot share additional media: " + cardData.getPhotoOmissionReason());
            }
        }

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();
        rec.setLatestActivityAt(now);

        // Complete follow-up task if specified
        if (request.getFollowUpIdToComplete() != null) {
            CrmFollowUp fu = crmFollowUpRepository.findById(request.getFollowUpIdToComplete())
                    .orElseThrow(() -> new EntityNotFoundException("Follow-up task not found with ID: " + request.getFollowUpIdToComplete()));

            if (!isFollowUpCorrelatedToRecommendation(fu, rec)) {
                throw new IllegalArgumentException(String.format(
                        "Follow-up task %s does not belong to recommendation %s or candidate %s",
                        fu.getId(), rec.getId(), rec.getCandidateProfile().getDisplayId()
                ));
            }

            fu.setStatus(CrmFollowUpStatus.COMPLETED);
            fu.setCompletedAt(now);
            fu.setOutcome(request.getOperationalOutcome() == RecommendationFeedbackCategory.NO_RESPONSE
                    ? "NO_RESPONSE: " + request.getNotes()
                    : request.getNotes());
            crmFollowUpRepository.save(fu);
            if (rec.getCrmCase() != null) {
                updateCaseNextFollowUp(rec.getCrmCase());
            }
        }

        // Schedule new follow-up if requested
        UUID scheduledFollowUpId = null;
        Instant scheduledFollowUpAt = null;
        if (request.getScheduleFollowUpHours() != null && request.getScheduleFollowUpHours() > 0) {
            CrmCase crmCase = rec.getCrmCase();
            if (crmCase == null && rec.getCustomerProfile().getUserAccount() != null) {
                crmCase = crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(rec.getCustomerProfile().getUserAccount().getId()).orElse(null);
            }
            if (crmCase != null) {
                scheduledFollowUpAt = now.plus(request.getScheduleFollowUpHours(), ChronoUnit.HOURS);
                CrmFollowUp newFu = new CrmFollowUp();
                newFu.setCrmCase(crmCase);
                newFu.setAssignedEmployee(currentEmployee != null ? currentEmployee : crmCase.getAssignedEmployee());
                newFu.setScheduledAt(scheduledFollowUpAt);
                newFu.setStatus(CrmFollowUpStatus.SCHEDULED);
                newFu.setChannel(request.getFollowUpChannel() != null ? request.getFollowUpChannel() : CrmFollowUpChannel.PHONE);
                newFu.setPurpose("[REC:" + rec.getId() + "] " + request.getNotes());
                newFu = crmFollowUpRepository.save(newFu);
                scheduledFollowUpId = newFu.getId();

                crmCase.setNextFollowUpAt(scheduledFollowUpAt);
                updateCaseNextFollowUp(crmCase);
            }
        }

        // Append recommendation event
        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(type);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(rec.getCurrentStatus());
        event.setNewStatus(rec.getCurrentStatus());
        event.setFeedbackCategory(request.getOperationalOutcome());
        event.setInternalNotes(request.getNotes());
        event.setIdempotencyKey(request.getIdempotencyKey());
        event.setMetadataJson(String.format(
                "{\"callDurationSeconds\":%s,\"callOutcome\":%s,\"operationalOutcome\":%s}",
                request.getCallDurationSeconds() != null ? request.getCallDurationSeconds() : "null",
                request.getCallOutcome() != null ? "\"" + escapeJson(request.getCallOutcome()) + "\"" : "null",
                request.getOperationalOutcome() != null ? "\"" + request.getOperationalOutcome().name() + "\"" : "null"
        ));
        event = eventRepository.save(event);

        // Sync with CRM Case Note if case exists
        if (rec.getCrmCase() != null) {
            CrmNoteType noteType = switch (type) {
                case CALL_LOGGED -> CrmNoteType.CALL_NOTE;
                case WHATSAPP_NOTE_ADDED -> CrmNoteType.WHATSAPP_NOTE;
                default -> CrmNoteType.INTERNAL_NOTE;
            };

            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(rec.getCrmCase());
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(noteType);
            caseNote.setNote(String.format("[%s on %s] %s",
                    type.name(), rec.getCandidateProfile().getDisplayId(), request.getNotes()));
            crmCaseNoteRepository.save(caseNote);
        }

        recommendationRepository.save(rec);

        return LogInteractionResponse.builder()
                .eventId(event.getId())
                .recommendationId(rec.getId())
                .eventType(event.getEventType())
                .currentStatus(rec.getCurrentStatus())
                .recordedAt(event.getEventTimestamp())
                .actorName(event.getActorName())
                .notes(event.getInternalNotes())
                .scheduledFollowUpAt(scheduledFollowUpAt)
                .scheduledFollowUpId(scheduledFollowUpId)
                .message("Interaction successfully logged as " + type.name())
                .build();
    }

    @Transactional
    public RequestAdditionalPhotosResponse requestAdditionalPhotos(UUID recommendationId, RequestAdditionalPhotosRequest request) {
        if (recommendationId == null) {
            throw new IllegalArgumentException("recommendationId is required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        PrivacySafeCandidateCardData cardData = privacyConsentService.extractPrivacySafeCardData(
                rec.getCustomerProfile(),
                rec.getCandidateProfile()
        );

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();
        rec.setLatestActivityAt(now);

        UUID followUpId = null;
        CrmCase crmCase = rec.getCrmCase();
        if (crmCase == null && rec.getCustomerProfile().getUserAccount() != null) {
            crmCase = crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(rec.getCustomerProfile().getUserAccount().getId()).orElse(null);
        }

        if (crmCase != null) {
            Instant followUpDue = now.plus(24, ChronoUnit.HOURS);
            List<CrmFollowUp> existingScheduled = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(crmCase.getId(), CrmFollowUpStatus.SCHEDULED);
            CrmFollowUp followUp = existingScheduled.stream()
                    .filter(fu -> isFollowUpCorrelatedToRecommendation(fu, rec) && fu.getPurpose().contains("photo consent"))
                    .findFirst()
                    .orElse(null);

            if (followUp != null) {
                followUp.setScheduledAt(followUpDue);
                followUp = crmFollowUpRepository.save(followUp);
            } else {
                followUp = new CrmFollowUp();
                followUp.setCrmCase(crmCase);
                followUp.setAssignedEmployee(currentEmployee != null ? currentEmployee : crmCase.getAssignedEmployee());
                followUp.setScheduledAt(followUpDue);
                followUp.setStatus(CrmFollowUpStatus.SCHEDULED);
                followUp.setChannel(CrmFollowUpChannel.PHONE);
                followUp.setPurpose("[REC:" + rec.getId() + "] Contact candidate " + rec.getCandidateProfile().getDisplayId() + " / guardian for photo consent approval");
                followUp = crmFollowUpRepository.save(followUp);
            }
            followUpId = followUp.getId();

            updateCaseNextFollowUp(crmCase);

            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(crmCase);
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(CrmNoteType.INTERNAL_NOTE);
            caseNote.setNote("Customer requested additional photos for candidate " + rec.getCandidateProfile().getDisplayId() +
                    (request != null && request.getCustomerNote() != null ? " - " + request.getCustomerNote() : ""));
            crmCaseNoteRepository.save(caseNote);
        }

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.MORE_PHOTOS_REQUESTED);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(rec.getCurrentStatus());
        event.setNewStatus(rec.getCurrentStatus());
        event.setInternalNotes(request != null ? request.getCustomerNote() : null);
        if (request != null) {
            event.setIdempotencyKey(request.getIdempotencyKey());
        }
        event.setMetadataJson(String.format("{\"photoAuthorized\":%b,\"photoOmissionReason\":%s}",
                cardData.isPhotoAuthorized(),
                cardData.getPhotoOmissionReason() != null ? "\"" + escapeJson(cardData.getPhotoOmissionReason()) + "\"" : "null"));
        eventRepository.save(event);

        recommendationRepository.save(rec);

        return RequestAdditionalPhotosResponse.builder()
                .recommendationId(rec.getId())
                .candidateProfileId(rec.getCandidateProfile().getId())
                .candidateDisplayId(rec.getCandidateProfile().getDisplayId())
                .status(rec.getCurrentStatus())
                .photoAuthorized(cardData.isPhotoAuthorized())
                .photoOmissionReason(cardData.getPhotoOmissionReason())
                .followUpTaskId(followUpId)
                .requestedAt(now)
                .message(cardData.isPhotoAuthorized()
                        ? "Candidate already has authorized photo on card."
                        : "Additional photo requested. Follow-up scheduled to obtain candidate / guardian authorization.")
                .build();
    }

    @Transactional
    public RequestAdditionalInfoResponse requestAdditionalInfo(UUID recommendationId, RequestAdditionalInfoRequest request) {
        if (recommendationId == null || request == null) {
            throw new IllegalArgumentException("recommendationId and request are required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        lifecycleManager.validateFormalLinkedGuard(rec, RecommendationStatus.NEED_MORE_INFO, RecommendationEventType.MORE_INFO_REQUESTED);
        lifecycleManager.validateTransition(rec.getCurrentStatus(), RecommendationStatus.NEED_MORE_INFO, RecommendationEventType.MORE_INFO_REQUESTED);

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();
        RecommendationStatus previousStatus = rec.getCurrentStatus();

        rec.setCurrentStatus(RecommendationStatus.NEED_MORE_INFO);
        rec.setLatestActivityAt(now);
        rec = recommendationRepository.saveAndFlush(rec);
        syncMutualPairSafely(rec);
        final CrmMatchRecommendation targetRec = rec;

        UUID followUpId = null;
        CrmCase crmCase = rec.getCrmCase();
        if (crmCase == null && rec.getCustomerProfile().getUserAccount() != null) {
            crmCase = crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(rec.getCustomerProfile().getUserAccount().getId()).orElse(null);
        }

        if (crmCase != null) {
            Instant followUpDue = now.plus(24, ChronoUnit.HOURS);
            List<CrmFollowUp> existingScheduled = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(crmCase.getId(), CrmFollowUpStatus.SCHEDULED);
            CrmFollowUp followUp = existingScheduled.stream()
                    .filter(fu -> isFollowUpCorrelatedToRecommendation(fu, targetRec) && fu.getPurpose().contains("Resolve requested info"))
                    .findFirst()
                    .orElse(null);

            if (followUp != null) {
                followUp.setScheduledAt(followUpDue);
                followUp = crmFollowUpRepository.save(followUp);
            } else {
                followUp = new CrmFollowUp();
                followUp.setCrmCase(crmCase);
                followUp.setAssignedEmployee(currentEmployee != null ? currentEmployee : crmCase.getAssignedEmployee());
                followUp.setScheduledAt(followUpDue);
                followUp.setStatus(CrmFollowUpStatus.SCHEDULED);
                followUp.setChannel(CrmFollowUpChannel.PHONE);
                followUp.setPurpose("[REC:" + rec.getId() + "] Resolve requested info for candidate " + rec.getCandidateProfile().getDisplayId() + ": " + request.getRequestedInformation());
                followUp = crmFollowUpRepository.save(followUp);
            }
            followUpId = followUp.getId();

            updateCaseNextFollowUp(crmCase);

            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(crmCase);
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(CrmNoteType.INTERNAL_NOTE);
            caseNote.setNote("Customer requested additional information for candidate " + rec.getCandidateProfile().getDisplayId() +
                    ": " + request.getRequestedInformation());
            crmCaseNoteRepository.save(caseNote);
        }

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.MORE_INFO_REQUESTED);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(previousStatus);
        event.setNewStatus(RecommendationStatus.NEED_MORE_INFO);
        event.setFeedbackCategory(RecommendationFeedbackCategory.NEED_MORE_INFO);
        event.setInternalNotes(request.getInternalNotes() != null ? request.getInternalNotes() : request.getRequestedInformation());
        event.setIdempotencyKey(request.getIdempotencyKey());
        event.setMetadataJson(String.format("{\"requestedInformation\":\"%s\"}", escapeJson(request.getRequestedInformation())));
        eventRepository.save(event);

        return RequestAdditionalInfoResponse.builder()
                .recommendationId(rec.getId())
                .candidateProfileId(rec.getCandidateProfile().getId())
                .status(rec.getCurrentStatus())
                .requestedInformation(request.getRequestedInformation())
                .followUpTaskId(followUpId)
                .requestedAt(now)
                .message("Additional information requested successfully. Status transitioned to NEED_MORE_INFO.")
                .build();
    }

    @Transactional
    public ReconsiderRecommendationResponse reconsiderRecommendation(UUID recommendationId, ReconsiderRecommendationRequest request) {
        if (recommendationId == null || request == null) {
            throw new IllegalArgumentException("recommendationId and request are required");
        }
        if (request.getReconsiderationReason() == null || request.getReconsiderationReason().isBlank()) {
            throw new IllegalArgumentException("reconsiderationReason is required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        lifecycleManager.validateFormalLinkedGuard(rec, RecommendationStatus.PREPARED, RecommendationEventType.RECONSIDERED);

        if (!lifecycleManager.canReshareRecommendation(rec)) {
            throw new IllegalStateException(lifecycleManager.getReshareBlockReasonForRecommendation(rec));
        }

        // Idempotency check
        if (request.getIdempotencyKey() != null) {
            Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                    .findByRecommendationIdAndIdempotencyKey(rec.getId(), request.getIdempotencyKey());
            if (existingEvent.isPresent() && existingEvent.get().getEventType() == RecommendationEventType.RECONSIDERED) {
                CrmMatchRecommendationEvent prep = eventRepository
                        .findTopByRecommendationIdAndEventTypeOrderByEventTimestampDesc(rec.getId(), RecommendationEventType.MESSAGE_PREPARED)
                        .orElse(existingEvent.get());
                RecommendationPreparationResponse prepResponse = toPreparationResponse(rec, rec.getCandidateProfile(), prep);
                return ReconsiderRecommendationResponse.builder()
                        .recommendationId(rec.getId())
                        .status(rec.getCurrentStatus())
                        .reconsideredAt(existingEvent.get().getEventTimestamp())
                        .reason(existingEvent.get().getInternalNotes())
                        .preparation(prepResponse)
                        .message("Recommendation already reconsidered (idempotent).")
                        .build();
            }
        }

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();
        RecommendationStatus previousStatus = rec.getCurrentStatus();

        rec.setCurrentStatus(RecommendationStatus.PREPARED);
        rec.setLatestActivityAt(now);
        if (currentEmployee != null) {
            rec.setAssignedEmployee(currentEmployee);
        }
        rec = recommendationRepository.saveAndFlush(rec);
        syncMutualPairSafely(rec);

        CrmMatchRecommendationEvent reconsideredEvent = new CrmMatchRecommendationEvent();
        reconsideredEvent.setRecommendation(rec);
        reconsideredEvent.setEventType(RecommendationEventType.RECONSIDERED);
        reconsideredEvent.setActorEmployee(currentEmployee);
        reconsideredEvent.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        reconsideredEvent.setEventTimestamp(now);
        reconsideredEvent.setPreviousStatus(previousStatus);
        reconsideredEvent.setNewStatus(RecommendationStatus.PREPARED);
        reconsideredEvent.setInternalNotes(request.getReconsiderationReason());
        reconsideredEvent.setIdempotencyKey(request.getIdempotencyKey());
        reconsideredEvent.setMetadataJson(String.format("{\"reason\":\"%s\"}", escapeJson(request.getReconsiderationReason())));
        eventRepository.save(reconsideredEvent);

        UUID newShareAttemptId = UUID.randomUUID();
        PrivacySafeCandidateCardData cardData = privacyConsentService.extractPrivacySafeCardData(
                rec.getCustomerProfile(),
                rec.getCandidateProfile()
        );
        String preparedMessage = messageBuilder.buildMessage(cardData, request.getCustomIntroduction());

        CrmMatchRecommendationEvent prepEvent = new CrmMatchRecommendationEvent();
        prepEvent.setRecommendation(rec);
        prepEvent.setEventType(RecommendationEventType.MESSAGE_PREPARED);
        prepEvent.setShareAttemptId(newShareAttemptId);
        prepEvent.setActorEmployee(currentEmployee);
        prepEvent.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        prepEvent.setEventTimestamp(now);
        prepEvent.setPreviousStatus(previousStatus);
        prepEvent.setNewStatus(RecommendationStatus.PREPARED);
        prepEvent.setMessageSnapshot(preparedMessage);
        prepEvent.setMetadataJson(String.format(
                "{\"channel\":\"WHATSAPP_MANUAL\",\"photoAuthorized\":%b,\"shareAttemptId\":\"%s\",\"isReconsideration\":true}",
                cardData.isPhotoAuthorized(), newShareAttemptId
        ));
        prepEvent = eventRepository.save(prepEvent);

        if (rec.getCrmCase() != null) {
            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(rec.getCrmCase());
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(CrmNoteType.INTERNAL_NOTE);
            caseNote.setNote(String.format("Reconsidered recommendation for candidate %s. Reason: %s",
                    rec.getCandidateProfile().getDisplayId(), request.getReconsiderationReason()));
            crmCaseNoteRepository.save(caseNote);
        }

        RecommendationPreparationResponse preparationResponse = toPreparationResponse(rec, rec.getCandidateProfile(), prepEvent, cardData);

        if (mutualInterestService != null) {
            mutualInterestService.syncFromRecommendationFeedback(rec, SideInterestDecision.NO_RESPONSE);
        }

        return ReconsiderRecommendationResponse.builder()
                .recommendationId(rec.getId())
                .status(RecommendationStatus.PREPARED)
                .reconsideredAt(now)
                .reason(request.getReconsiderationReason())
                .preparation(preparationResponse)
                .message("Recommendation successfully reconsidered and prepared for resharing.")
                .build();
    }

    @Transactional
    public LogInteractionResponse completeRecommendationFollowUp(
            UUID recommendationId,
            UUID followUpId,
            String outcome,
            RecommendationFeedbackCategory operationalOutcome
    ) {
        if (recommendationId == null || followUpId == null) {
            throw new IllegalArgumentException("recommendationId and followUpId are required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());

        CrmFollowUp followUp = crmFollowUpRepository.findById(followUpId)
                .orElseThrow(() -> new EntityNotFoundException("Follow-up task not found with ID: " + followUpId));

        // Follow-up isolation invariant: verify that followUp belongs to this recommendation/candidate
        if (!isFollowUpCorrelatedToRecommendation(followUp, rec)) {
            throw new IllegalArgumentException(String.format(
                    "Follow-up task %s does not belong to recommendation %s or candidate %s",
                    followUpId, rec.getId(), rec.getCandidateProfile().getDisplayId()
            ));
        }

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();

        followUp.setStatus(CrmFollowUpStatus.COMPLETED);
        followUp.setCompletedAt(now);
        followUp.setOutcome(outcome != null ? outcome : (operationalOutcome != null ? operationalOutcome.name() : "Completed"));
        crmFollowUpRepository.save(followUp);

        if (rec.getCrmCase() != null) {
            updateCaseNextFollowUp(rec.getCrmCase());
        }

        rec.setLatestActivityAt(now);
        recommendationRepository.save(rec);

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.FOLLOW_UP_COMPLETED);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(rec.getCurrentStatus());
        event.setNewStatus(rec.getCurrentStatus());
        event.setFeedbackCategory(operationalOutcome);
        event.setInternalNotes(followUp.getOutcome());
        event.setMetadataJson(String.format("{\"followUpId\":\"%s\",\"outcome\":\"%s\"}",
                followUpId, escapeJson(followUp.getOutcome())));
        event = eventRepository.save(event);

        return LogInteractionResponse.builder()
                .eventId(event.getId())
                .recommendationId(rec.getId())
                .eventType(event.getEventType())
                .currentStatus(rec.getCurrentStatus())
                .recordedAt(event.getEventTimestamp())
                .actorName(event.getActorName())
                .notes(event.getInternalNotes())
                .message("Follow-up successfully completed.")
                .build();
    }

    @Transactional(readOnly = true)
    public RecommendationActionSummaryResponse getRecommendationActions(UUID recommendationId) {
        if (recommendationId == null) {
            throw new IllegalArgumentException("recommendationId is required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());

        List<RecommendationActionSummaryResponse.PendingFollowUpSummary> pendingSummaries = List.of();
        CrmCase crmCase = rec.getCrmCase();
        if (crmCase == null && rec.getCustomerProfile().getUserAccount() != null) {
            crmCase = crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(rec.getCustomerProfile().getUserAccount().getId()).orElse(null);
        }

        if (crmCase != null) {
            List<CrmFollowUp> followUps = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(crmCase.getId(), CrmFollowUpStatus.SCHEDULED);
            pendingSummaries = followUps.stream()
                    .filter(fu -> isFollowUpCorrelatedToRecommendation(fu, rec))
                    .map(fu -> RecommendationActionSummaryResponse.PendingFollowUpSummary.builder()
                            .followUpId(fu.getId())
                            .taskType(fu.getChannel() != null ? fu.getChannel().name() : "GENERAL")
                            .description(fu.getPurpose())
                            .scheduledAt(fu.getScheduledAt())
                            .assignedStaff(fu.getAssignedEmployee() != null ? fu.getAssignedEmployee().getFullName() : null)
                            .build())
                    .toList();
        }

        RecommendationFeedbackCategory lastCategory = eventRepository
                .findTopByRecommendationIdAndEventTypeOrderByEventTimestampDesc(rec.getId(), RecommendationEventType.FEEDBACK_RECORDED)
                .map(CrmMatchRecommendationEvent::getFeedbackCategory)
                .orElse(null);

        return RecommendationActionSummaryResponse.builder()
                .recommendationId(rec.getId())
                .customerProfileId(rec.getCustomerProfile().getId())
                .candidateProfileId(rec.getCandidateProfile().getId())
                .candidateDisplayId(rec.getCandidateProfile().getDisplayId())
                .currentStatus(rec.getCurrentStatus())
                .shareCount(rec.getShareCount())
                .readyForFormalRequest(rec.getCurrentStatus() == RecommendationStatus.INTERESTED)
                .canReshare(lifecycleManager.canReshareRecommendation(rec))
                .reshareBlockReason(lifecycleManager.getReshareBlockReasonForRecommendation(rec))
                .lastSharedAt(rec.getLastSharedAt())
                .lastFeedbackAt(rec.getLastFeedbackAt())
                .lastFeedbackCategory(lastCategory)
                .lastRejectionReason(rec.getLastRejectionReason())
                .lastRejectionNotes(rec.getLastRejectionNotes())
                .pendingFollowUps(pendingSummaries)
                .build();
    }

    @Transactional(readOnly = true)
    public RecommendationActionReadinessResponse getActionReadiness(UUID customerProfileId, UUID candidateProfileId) {
        if (customerProfileId == null || candidateProfileId == null) {
            throw new IllegalArgumentException("customerProfileId and candidateProfileId are required");
        }

        UserProfile customer = userProfileRepository.findById(customerProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Customer profile not found with ID: " + customerProfileId));

        UserProfile candidate = userProfileRepository.findById(candidateProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Candidate profile not found with ID: " + candidateProfileId));

        CrmCase crmCase = customer.getUserAccount() != null
                ? crmCaseRepository.findTopByUserAccountIdOrderByUpdatedAtDesc(customer.getUserAccount().getId()).orElse(null)
                : null;

        permissionValidator.assertCanAccessCustomerAndCase(customer, crmCase);

        CrmMatchRecommendation rec = recommendationRepository
                .findByCustomerProfileIdAndCandidateProfileIdWithProfiles(customerProfileId, candidateProfileId)
                .orElse(null);

        List<RecommendationActionOption> actions = determineAvailableActions(rec, customer, candidate);

        return RecommendationActionReadinessResponse.builder()
                .recommendationId(rec != null ? rec.getId() : null)
                .customerProfileId(customerProfileId)
                .candidateProfileId(candidateProfileId)
                .candidateDisplayId(candidate.getDisplayId())
                .currentStatus(rec != null ? rec.getCurrentStatus() : null)
                .shareCount(rec != null ? rec.getShareCount() : 0)
                .previouslyShared(rec != null && rec.getShareCount() > 0)
                .lastSharedAt(rec != null ? rec.getLastSharedAt() : null)
                .formalWorkflowLinked(rec != null && (rec.getFormalProposal() != null || rec.getFormalRishtaRequest() != null))
                .formalProposalId(rec != null && rec.getFormalProposal() != null ? rec.getFormalProposal().getId() : null)
                .formalRishtaRequestId(rec != null && rec.getFormalRishtaRequest() != null ? rec.getFormalRishtaRequest().getId() : null)
                .availableActions(actions)
                .build();
    }

    public List<RecommendationActionOption> determineAvailableActions(
            CrmMatchRecommendation rec,
            UserProfile customer,
            UserProfile candidate
    ) {
        List<RecommendationActionOption> options = new ArrayList<>();

        // 1. PREPARE_NEW
        if (rec == null) {
            options.add(RecommendationActionOption.builder()
                    .action(RecommendationActionType.PREPARE_NEW)
                    .eligible(true)
                    .reason("Profile ready for personalized recommendation preparation.")
                    .build());
        } else if (rec.getCurrentStatus() == RecommendationStatus.PREPARED) {
            options.add(RecommendationActionOption.builder()
                    .action(RecommendationActionType.PREPARE_NEW)
                    .eligible(true)
                    .reason("Recommendation is prepared. You can update introduction and regenerate message.")
                    .build());
        } else if (rec.getCurrentStatus() == RecommendationStatus.NOT_INTERESTED || rec.getCurrentStatus() == RecommendationStatus.CLOSED) {
            options.add(RecommendationActionOption.builder()
                    .action(RecommendationActionType.PREPARE_NEW)
                    .eligible(false)
                    .reason("Recommendation was closed or rejected. Use RECONSIDER to prepare again.")
                    .build());
        } else {
            options.add(RecommendationActionOption.builder()
                    .action(RecommendationActionType.PREPARE_NEW)
                    .eligible(false)
                    .reason("Recommendation is currently active (" + rec.getCurrentStatus() + ").")
                    .build());
        }

        // 2. VIEW_HISTORY
        options.add(RecommendationActionOption.builder()
                .action(RecommendationActionType.VIEW_HISTORY)
                .eligible(rec != null)
                .reason(rec != null ? "Timeline and event history available." : "No recommendation history exists for this candidate.")
                .build());

        // 3. AWAIT_FEEDBACK
        boolean isAwaiting = rec != null && (rec.getCurrentStatus() == RecommendationStatus.AWAITING_FEEDBACK || rec.getCurrentStatus() == RecommendationStatus.MAYBE);
        options.add(RecommendationActionOption.builder()
                .action(RecommendationActionType.AWAIT_FEEDBACK)
                .eligible(isAwaiting)
                .reason(isAwaiting ? "Awaiting customer response." : "Recommendation is not awaiting feedback.")
                .build());

        // 4. RECORD_FEEDBACK
        boolean canRecordFeedback = rec != null && (
                rec.getCurrentStatus() == RecommendationStatus.AWAITING_FEEDBACK
                || rec.getCurrentStatus() == RecommendationStatus.MAYBE
                || rec.getCurrentStatus() == RecommendationStatus.NEED_MORE_INFO
                || rec.getCurrentStatus() == RecommendationStatus.INTERESTED
        );
        options.add(RecommendationActionOption.builder()
                .action(RecommendationActionType.RECORD_FEEDBACK)
                .eligible(canRecordFeedback)
                .reason(canRecordFeedback ? "Ready to record customer feedback." : "Cannot record feedback until recommendation is manually shared.")
                .build());

        // 5. REQUEST_MORE_INFORMATION
        boolean canRequestInfo = rec != null && (
                rec.getCurrentStatus() == RecommendationStatus.AWAITING_FEEDBACK
                || rec.getCurrentStatus() == RecommendationStatus.MAYBE
                || rec.getCurrentStatus() == RecommendationStatus.NEED_MORE_INFO
        );
        options.add(RecommendationActionOption.builder()
                .action(RecommendationActionType.REQUEST_MORE_INFORMATION)
                .eligible(canRequestInfo)
                .reason(canRequestInfo ? "Customer can request additional details or photos." : "Recommendation is not in an active inquiry state.")
                .build());

        // 6. RECONSIDER
        boolean canReshare = rec != null && lifecycleManager.canReshareRecommendation(rec);
        String reshareReason = rec != null ? lifecycleManager.getReshareBlockReasonForRecommendation(rec) : "Candidate has not been shared or rejected yet.";
        options.add(RecommendationActionOption.builder()
                .action(RecommendationActionType.RECONSIDER)
                .eligible(canReshare)
                .reason(canReshare ? "Candidate was previously rejected or closed and can be reconsidered." : reshareReason)
                .build());

        // 7. START_FORMAL_REQUEST
        if (rec != null && rec.getCurrentStatus() == RecommendationStatus.INTERESTED) {
            boolean formalLinked = rec.getFormalProposal() != null || rec.getFormalRishtaRequest() != null;
            options.add(RecommendationActionOption.builder()
                    .action(RecommendationActionType.START_FORMAL_REQUEST)
                    .eligible(!formalLinked)
                    .reason(!formalLinked ? "Customer confirmed interest. Ready to initiate formal proposal progression." : "Formal workflow already active for this recommendation.")
                    .build());
        } else {
            options.add(RecommendationActionOption.builder()
                    .action(RecommendationActionType.START_FORMAL_REQUEST)
                    .eligible(false)
                    .reason("Formal conversion requires customer interest (INTERESTED status) and Wali authorization.")
                    .build());
        }

        return options;
    }

    @Transactional
    public ConvertToFormalProposalResponse convertToFormalProposal(UUID recommendationId, ConvertToFormalProposalRequest request) {
        if (recommendationId == null || request == null) {
            throw new IllegalArgumentException("recommendationId and request are required");
        }

        if (request.getWaliAuthorizationConfirmed() == null || !request.getWaliAuthorizationConfirmed()) {
            throw new IllegalArgumentException("Formal proposal conversion requires explicit confirmation of Wali / family authorization.");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());

        // Guard: Must be in INTERESTED status
        if (rec.getCurrentStatus() != RecommendationStatus.INTERESTED) {
            throw new IllegalStateException("Only recommendations with customer feedback INTERESTED can be converted to a formal proposal. Current status: " + rec.getCurrentStatus());
        }

        // Idempotency: Already linked to a formal proposal?
        if (rec.getFormalProposal() != null) {
            return ConvertToFormalProposalResponse.builder()
                    .recommendationId(rec.getId())
                    .recommendationBusinessId(rec.getBusinessId())
                    .formalProposalId(rec.getFormalProposal().getId())
                    .formalProposalBusinessId(rec.getFormalProposal().getBusinessId())
                    .recommendationStatus(rec.getCurrentStatus())
                    .proposalStatus(rec.getFormalProposal().getStatus())
                    .convertedAt(rec.getFormalProposal().getCreatedAt())
                    .actorName(rec.getFormalProposal().getDispatchedByName())
                    .idempotentReplay(true)
                    .message("Recommendation is already linked to formal proposal " + rec.getFormalProposal().getId() + " (idempotent replay).")
                    .build();
        }

        // Idempotency key check against events
        if (request.getIdempotencyKey() != null) {
            Optional<CrmMatchRecommendationEvent> existingEvent = eventRepository
                    .findByRecommendationIdAndIdempotencyKey(rec.getId(), request.getIdempotencyKey());
            if (existingEvent.isPresent() && existingEvent.get().getEventType() == RecommendationEventType.FORMAL_REQUEST_LINKED) {
                UUID proposalId = rec.getFormalProposal() != null ? rec.getFormalProposal().getId() : null;
                return ConvertToFormalProposalResponse.builder()
                        .recommendationId(rec.getId())
                        .recommendationBusinessId(rec.getBusinessId())
                        .formalProposalId(proposalId)
                        .formalProposalBusinessId(rec.getFormalProposal() != null ? rec.getFormalProposal().getBusinessId() : null)
                        .recommendationStatus(rec.getCurrentStatus())
                        .proposalStatus(rec.getFormalProposal() != null ? rec.getFormalProposal().getStatus() : ProposalStatus.SENT)
                        .convertedAt(existingEvent.get().getEventTimestamp())
                        .actorName(existingEvent.get().getActorName())
                        .idempotentReplay(true)
                        .message("Formal proposal conversion already executed with idempotency key.")
                        .build();
            }
        }

        // Revalidate candidate eligibility and absence of bilateral user blocks
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();

        // Verifiable Wali / Parent authorization check
        if (request.getAuthorizationSource() == null || request.getAuthorizationSource().isBlank()) {
            throw new IllegalArgumentException("Formal proposal conversion requires a verifiable authorization source (authorizationSource is required).");
        }

        ParentProfile customerParent = null;
        if (rec.getCustomerProfile().getUserAccount() != null) {
            customerParent = parentProfileRepository.findByUserAccountId(rec.getCustomerProfile().getUserAccount().getId()).orElse(null);
        }

        if (customerParent == null) {
            throw new IllegalStateException("Formal conversion blocked: Customer profile " +
                    rec.getCustomerProfile().getDisplayId() + " has no registered Parent/Wali profile. " +
                    "A registered guardian record with verified contact details is required to progress formally.");
        }

        if (customerParent.getParentName() == null || customerParent.getParentName().isBlank() ||
                customerParent.getParentPhone() == null || customerParent.getParentPhone().isBlank()) {
            throw new IllegalStateException("Formal conversion blocked: Registered Parent/Wali profile for " +
                    rec.getCustomerProfile().getDisplayId() + " is incomplete (missing guardian name or phone).");
        }

        String waliName = customerParent.getParentName().trim();
        String waliRelation = customerParent.getParentRelation() != null ? customerParent.getParentRelation().name() : "GUARDIAN";

        // Validate guardianName if provided by CRM against registered Parent/Wali record
        if (request.getGuardianName() != null && !request.getGuardianName().isBlank()) {
            if (!request.getGuardianName().trim().equalsIgnoreCase(waliName)) {
                throw new IllegalArgumentException("Provided guardianName '" + request.getGuardianName() +
                        "' does not match registered Wali name on file: " + waliName);
            }
        }

        // Validate guardianRelation if provided by CRM against registered Parent/Wali record
        if (request.getGuardianRelation() != null && customerParent.getParentRelation() != null) {
            if (request.getGuardianRelation() != customerParent.getParentRelation()) {
                throw new IllegalArgumentException("Provided guardianRelation '" + request.getGuardianRelation() +
                        "' does not match registered Wali relation on file: " + customerParent.getParentRelation());
            }
        }

        String authorizationSource = request.getAuthorizationSource().trim();
        String consentScope = request.getConsentScope() != null && !request.getConsentScope().isBlank()
                ? request.getConsentScope().trim()
                : "FORMAL_PROPOSAL_DISPATCH";
        Instant authorizedAt = request.getAuthorizationTimestamp() != null
                ? request.getAuthorizationTimestamp()
                : now;

        // Check if an active formal proposal already exists between these profiles
        Proposal formalProposal = proposalRepository.findTopByProfiles(
                rec.getCustomerProfile().getId(),
                rec.getCandidateProfile().getId()
        ).orElse(null);

        boolean newlyDispatched = false;
        if (formalProposal == null) {
            SendProposalRequest sendRequest = new SendProposalRequest();
            sendRequest.setFromProfileId(rec.getCustomerProfile().getId());
            sendRequest.setToProfileId(rec.getCandidateProfile().getId());
            sendRequest.setCrmCaseId(rec.getCrmCase() != null ? rec.getCrmCase().getId() : null);
            sendRequest.setDispatchChannel(request.getDispatchChannel() != null ? request.getDispatchChannel() : ProposalDispatchChannel.WHATSAPP_MANUAL);
            sendRequest.setSourceType(ProposalSourceType.FIND_MATCHES);
            sendRequest.setNote(request.getFormalNote());
            sendRequest.setShareProfilePhoto(request.isShareProfilePhoto());
            sendRequest.setWaliAuthorizationConfirmed(request.getWaliAuthorizationConfirmed());
            sendRequest.setGuardianName(request.getGuardianName() != null ? request.getGuardianName() : waliName);
            sendRequest.setGuardianRelation(request.getGuardianRelation() != null ? request.getGuardianRelation() : customerParent.getParentRelation());
            sendRequest.setAuthorizationSource(authorizationSource);
            sendRequest.setEvidenceReference(request.getEvidenceReference());
            sendRequest.setConsentScope(consentScope);
            sendRequest.setAuthorizedAt(authorizedAt);
            sendRequest.setIdempotencyKey(request.getIdempotencyKey());

            try {
                ProposalResponse proposalResponse = proposalDispatchService.sendProposal(sendRequest);
                formalProposal = proposalRepository.findById(proposalResponse.getProposalId())
                        .orElseThrow(() -> new EntityNotFoundException("Dispatched proposal not found"));
                newlyDispatched = true;
            } catch (IllegalArgumentException | com.shadiwaley.server.common.exception.LifecycleConflictException ex) {
                // If active proposal already exists, link existing active proposal safely
                formalProposal = proposalRepository.findActiveByProfilePair(
                        rec.getCustomerProfile().getId(),
                        rec.getCandidateProfile().getId(),
                        com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy.ACTIVE_STATUSES
                ).stream().findFirst().orElseThrow(() -> ex);
            }
        }

        // Link formal proposal to recommendation
        rec.setFormalProposal(formalProposal);
        rec.setLatestActivityAt(now);
        if (currentEmployee != null) {
            rec.setAssignedEmployee(currentEmployee);
        }
        rec = recommendationRepository.saveAndFlush(rec);
        syncMutualPairSafely(rec);

        // Record FORMAL_REQUEST_LINKED event with strict PII minimization (no guardian phone numbers)
        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.FORMAL_REQUEST_LINKED);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(RecommendationStatus.INTERESTED);
        event.setNewStatus(RecommendationStatus.INTERESTED);
        event.setInternalNotes("Formal proposal linked: " + formalProposal.getId() + (request.getFormalNote() != null ? " - " + request.getFormalNote() : ""));
        event.setIdempotencyKey(request.getIdempotencyKey());
        event.setMetadataJson(String.format(
                "{\"formalProposalId\":\"%s\",\"parentProfileId\":\"%s\",\"waliAuthorizationConfirmed\":true,\"consentVerificationMode\":\"CRM_ATTESTED_GUARDIAN_DECLARATION\",\"mutualConsentVerified\":false,\"waliName\":\"%s\",\"waliRelation\":\"%s\",\"consentScope\":\"%s\",\"authorizationSource\":\"%s\",\"authorizedAt\":\"%s\",\"actorId\":\"%s\",\"newlyDispatched\":%b}",
                formalProposal.getId(),
                customerParent.getId(),
                escapeJson(waliName),
                escapeJson(waliRelation),
                escapeJson(consentScope),
                escapeJson(authorizationSource),
                authorizedAt.toString(),
                currentEmployee != null ? currentEmployee.getId().toString() : "SYSTEM",
                newlyDispatched
        ));
        eventRepository.save(event);

        // Complete any pending follow-ups for this candidate
        if (rec.getCrmCase() != null) {
            List<CrmFollowUp> pendingFollowUps = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(rec.getCrmCase().getId(), CrmFollowUpStatus.SCHEDULED);
            for (CrmFollowUp fu : pendingFollowUps) {
                if (isFollowUpCorrelatedToRecommendation(fu, rec)) {
                    fu.setStatus(CrmFollowUpStatus.COMPLETED);
                    fu.setCompletedAt(now);
                    fu.setOutcome("Formal proposal created and linked: " + formalProposal.getId());
                    crmFollowUpRepository.save(fu);
                }
            }
            updateCaseNextFollowUp(rec.getCrmCase());

            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(rec.getCrmCase());
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(CrmNoteType.INTERNAL_NOTE);
            caseNote.setNote(String.format("Formal Proposal %s dispatched for candidate %s with verified Wali authorization.",
                    formalProposal.getId(), rec.getCandidateProfile().getDisplayId()));
            crmCaseNoteRepository.save(caseNote);
        }

        return ConvertToFormalProposalResponse.builder()
                .recommendationId(rec.getId())
                .recommendationBusinessId(rec.getBusinessId())
                .formalProposalId(formalProposal.getId())
                .formalProposalBusinessId(formalProposal.getBusinessId())
                .recommendationStatus(rec.getCurrentStatus())
                .proposalStatus(formalProposal.getStatus())
                .convertedAt(now)
                .actorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent")
                .idempotentReplay(false)
                .message("Recommendation successfully progressed to formal proposal " + formalProposal.getId())
                .build();
    }

    @Transactional
    public ConvertToFormalProposalResponse linkRishtaRequest(UUID recommendationId, UUID rishtaRequestId) {
        if (recommendationId == null || rishtaRequestId == null) {
            throw new IllegalArgumentException("recommendationId and rishtaRequestId are required");
        }

        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());

        // Idempotency check: Already linked to this RishtaRequest?
        if (rec.getFormalRishtaRequest() != null) {
            if (rec.getFormalRishtaRequest().getId().equals(rishtaRequestId)) {
                return ConvertToFormalProposalResponse.builder()
                        .recommendationId(rec.getId())
                        .recommendationBusinessId(rec.getBusinessId())
                        .formalRishtaRequestId(rec.getFormalRishtaRequest().getId())
                        .formalRishtaRequestBusinessId(rec.getFormalRishtaRequest().getBusinessId())
                        .recommendationStatus(rec.getCurrentStatus())
                        .rishtaRequestStatus(rec.getFormalRishtaRequest().getStatus())
                        .convertedAt(rec.getFormalRishtaRequest().getCreatedAt())
                        .idempotentReplay(true)
                        .message("Recommendation is already linked to RishtaRequest " + rishtaRequestId + " (idempotent replay).")
                        .build();
            }
            throw new IllegalStateException("Recommendation is already linked to RishtaRequest: " + rec.getFormalRishtaRequest().getId());
        }
        if (rec.getFormalProposal() != null) {
            throw new IllegalStateException("Recommendation is already linked to formal proposal: " + rec.getFormalProposal().getId());
        }

        RishtaRequest rishta = rishtaRequestRepository.findById(rishtaRequestId)
                .orElseThrow(() -> new EntityNotFoundException("RishtaRequest not found with ID: " + rishtaRequestId));

        if (rishta.getSenderProfile() == null || rishta.getReceiverProfile() == null) {
            throw new IllegalArgumentException("RishtaRequest " + rishtaRequestId + " has incomplete profile bindings.");
        }

        UUID custId = rec.getCustomerProfile().getId();
        UUID candId = rec.getCandidateProfile().getId();
        boolean matches = (rishta.getSenderProfile().getId().equals(custId) && rishta.getReceiverProfile().getId().equals(candId))
                || (rishta.getSenderProfile().getId().equals(candId) && rishta.getReceiverProfile().getId().equals(custId));

        if (!matches) {
            throw new IllegalArgumentException("RishtaRequest " + rishtaRequestId + " does not match the profiles of this recommendation.");
        }

        if (rishta.getStatus() == com.shadiwaley.server.rishta.domain.RishtaRequestStatus.REJECTED
                || rishta.getStatus() == com.shadiwaley.server.rishta.domain.RishtaRequestStatus.CANCELLED) {
            throw new IllegalStateException("Cannot link terminated RishtaRequest with status: " + rishta.getStatus());
        }

        EmployeeAccount currentEmployee = permissionValidator.getCurrentEmployeeOrNull();
        Instant now = Instant.now();

        rec.setFormalRishtaRequest(rishta);
        rec.setLatestActivityAt(now);
        rec = recommendationRepository.saveAndFlush(rec);
        syncMutualPairSafely(rec);

        CrmMatchRecommendationEvent event = new CrmMatchRecommendationEvent();
        event.setRecommendation(rec);
        event.setEventType(RecommendationEventType.FORMAL_REQUEST_LINKED);
        event.setActorEmployee(currentEmployee);
        event.setActorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent");
        event.setEventTimestamp(now);
        event.setPreviousStatus(rec.getCurrentStatus());
        event.setNewStatus(rec.getCurrentStatus());
        event.setInternalNotes("Bilateral RishtaRequest linked: " + rishta.getId());
        event.setMetadataJson(String.format("{\"formalRishtaRequestId\":\"%s\",\"status\":\"%s\"}", rishta.getId(), rishta.getStatus()));
        eventRepository.save(event);

        // Complete any pending follow-ups for this candidate
        if (rec.getCrmCase() != null) {
            List<CrmFollowUp> pendingFollowUps = crmFollowUpRepository
                    .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(rec.getCrmCase().getId(), CrmFollowUpStatus.SCHEDULED);
            for (CrmFollowUp fu : pendingFollowUps) {
                if (isFollowUpCorrelatedToRecommendation(fu, rec)) {
                    fu.setStatus(CrmFollowUpStatus.COMPLETED);
                    fu.setCompletedAt(now);
                    fu.setOutcome("Formal RishtaRequest linked: " + rishta.getId());
                    crmFollowUpRepository.save(fu);
                }
            }
            updateCaseNextFollowUp(rec.getCrmCase());

            CrmCaseNote caseNote = new CrmCaseNote();
            caseNote.setCrmCase(rec.getCrmCase());
            caseNote.setEmployee(currentEmployee);
            caseNote.setNoteType(CrmNoteType.INTERNAL_NOTE);
            caseNote.setNote(String.format("Formal RishtaRequest %s linked for candidate %s.",
                    rishta.getId(), rec.getCandidateProfile().getDisplayId()));
            crmCaseNoteRepository.save(caseNote);
        }

        return ConvertToFormalProposalResponse.builder()
                .recommendationId(rec.getId())
                .recommendationBusinessId(rec.getBusinessId())
                .formalRishtaRequestId(rishta.getId())
                .formalRishtaRequestBusinessId(rishta.getBusinessId())
                .recommendationStatus(rec.getCurrentStatus())
                .rishtaRequestStatus(rishta.getStatus())
                .convertedAt(now)
                .actorName(currentEmployee != null ? currentEmployee.getFullName() : "CRM Agent")
                .idempotentReplay(false)
                .message("Bilateral RishtaRequest " + rishta.getId() + " successfully linked to recommendation.")
                .build();
    }

    public boolean isFollowUpCorrelatedToRecommendation(CrmFollowUp fu, CrmMatchRecommendation rec) {
        if (fu == null || rec == null || fu.getPurpose() == null || rec.getId() == null) {
            return false;
        }
        String purpose = fu.getPurpose();

        // 1. Authoritative structured [REC:<uuid>] correlation:
        // If a [REC: marker is present, it MUST strictly match this recommendation's ID.
        // If it belongs to another recommendation [REC:<otherId>], immediately return false.
        if (purpose.contains("[REC:")) {
            return purpose.contains("[REC:" + rec.getId() + "]") || purpose.contains(rec.getId().toString());
        }

        // 2. Fallback for legacy follow-ups created without [REC: tag:
        // Use word-boundary regex to prevent substring collisions (e.g. CAND-1 matching CAND-10 or CAND-100)
        if (rec.getCandidateProfile() != null && rec.getCandidateProfile().getDisplayId() != null) {
            String displayId = rec.getCandidateProfile().getDisplayId();
            return java.util.regex.Pattern.compile("\\b" + java.util.regex.Pattern.quote(displayId) + "\\b").matcher(purpose).find();
        }
        return false;
    }

    @Transactional(readOnly = true)
    public byte[] generateCardImage(UUID recommendationId) {
        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());
        privacyConsentService.validateCandidateEligibility(rec.getCustomerProfile(), rec.getCandidateProfile());

        PrivacySafeCandidateCardData cardData = privacyConsentService.extractPrivacySafeCardData(
                rec.getCustomerProfile(),
                rec.getCandidateProfile()
        );

        return cardGeneratorService.generateCard(cardData);
    }

    @Transactional(readOnly = true)
    public CustomerRecommendationPageResponse getCustomerRecommendations(
            UUID customerProfileId,
            RecommendationStatus statusFilter,
            Pageable pageable
    ) {
        UserProfile customerProfile = userProfileRepository.findById(customerProfileId)
                .orElseThrow(() -> new EntityNotFoundException("Customer profile not found with ID: " + customerProfileId));

        permissionValidator.assertCanAccessCustomerAndCase(customerProfile, null);

        Page<CrmMatchRecommendation> page = statusFilter != null
                ? recommendationRepository.findByCustomerProfileIdAndCurrentStatusWithDetails(customerProfileId, statusFilter, pageable)
                : recommendationRepository.findByCustomerProfileIdWithDetails(customerProfileId, pageable);

        List<CustomerRecommendationHistoryItem> items = page.getContent().stream()
                .map(this::toHistoryItem)
                .toList();

        return CustomerRecommendationPageResponse.builder()
                .recommendations(items)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public RecommendationEventPageResponse getRecommendationEvents(UUID recommendationId, Pageable pageable) {
        CrmMatchRecommendation rec = recommendationRepository.findByIdWithProfiles(recommendationId)
                .orElseThrow(() -> new EntityNotFoundException("Recommendation not found with ID: " + recommendationId));

        permissionValidator.assertCanAccessCustomerAndCase(rec.getCustomerProfile(), rec.getCrmCase());

        Page<CrmMatchRecommendationEvent> page = eventRepository.findByRecommendationIdWithActor(recommendationId, pageable);

        List<RecommendationEventTimelineItem> items = page.getContent().stream()
                .map(this::toTimelineItem)
                .toList();

        return RecommendationEventPageResponse.builder()
                .events(items)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    private void updateCaseNextFollowUp(CrmCase crmCase) {
        if (crmCase == null) return;
        List<CrmFollowUp> remaining = crmFollowUpRepository
                .findByCrmCaseIdAndStatusOrderByScheduledAtAsc(crmCase.getId(), CrmFollowUpStatus.SCHEDULED);
        if (!remaining.isEmpty()) {
            crmCase.setNextFollowUpAt(remaining.get(0).getScheduledAt());
        } else {
            crmCase.setNextFollowUpAt(null);
        }
        crmCaseRepository.save(crmCase);
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private RecordFeedbackResponse toRecordFeedbackResponse(CrmMatchRecommendation rec, CrmMatchRecommendationEvent event) {
        return RecordFeedbackResponse.builder()
                .recommendationId(rec.getId())
                .status(rec.getCurrentStatus())
                .feedbackCategory(event.getFeedbackCategory())
                .lastFeedbackAt(rec.getLastFeedbackAt())
                .lastRejectionReason(rec.getLastRejectionReason())
                .lastRejectionNotes(rec.getLastRejectionNotes())
                .readyForFormalRequest(rec.getCurrentStatus() == RecommendationStatus.INTERESTED)
                .nextFollowUpAt(rec.getCrmCase() != null ? rec.getCrmCase().getNextFollowUpAt() : null)
                .message("Customer feedback successfully recorded as " + event.getFeedbackCategory())
                .build();
    }

    private LogInteractionResponse toLogInteractionResponse(CrmMatchRecommendationEvent event, CrmMatchRecommendation rec) {
        return LogInteractionResponse.builder()
                .eventId(event.getId())
                .recommendationId(rec.getId())
                .eventType(event.getEventType())
                .currentStatus(rec.getCurrentStatus())
                .recordedAt(event.getEventTimestamp())
                .actorName(event.getActorName())
                .notes(event.getInternalNotes())
                .message("Interaction successfully recorded.")
                .build();
    }

    private RecommendationPreparationResponse toPreparationResponse(
            CrmMatchRecommendation recommendation,
            UserProfile candidateProfile,
            CrmMatchRecommendationEvent event,
            PrivacySafeCandidateCardData cardData
    ) {
        return RecommendationPreparationResponse.builder()
                .recommendationId(recommendation.getId())
                .recommendationBusinessId(recommendation.getBusinessId())
                .shareAttemptId(event.getShareAttemptId())
                .customerProfileId(recommendation.getCustomerProfile().getId())
                .customerBusinessId(recommendation.getCustomerProfile().getDisplayId())
                .candidateProfileId(candidateProfile.getId())
                .candidateDisplayId(candidateProfile.getDisplayId())
                .candidateBusinessId(candidateProfile.getDisplayId())
                .candidateFirstName(candidateProfile.getCandidateFirstName())
                .status(recommendation.getCurrentStatus())
                .preparedMessage(event.getMessageSnapshot())
                .cardAvailable(true)
                .cardDownloadUrl(String.format("/api/v1/admin/crm/recommendations/%s/card?attemptId=%s",
                        recommendation.getId(), event.getShareAttemptId()))
                .photoAuthorized(cardData != null && cardData.isPhotoAuthorized())
                .photoOmissionReason(cardData != null ? cardData.getPhotoOmissionReason() : null)
                .preparedAt(event.getEventTimestamp())
                .build();
    }

    private RecommendationPreparationResponse toPreparationResponse(
            CrmMatchRecommendation recommendation,
            UserProfile candidateProfile,
            CrmMatchRecommendationEvent event
    ) {
        PrivacySafeCandidateCardData cardData = privacyConsentService.extractPrivacySafeCardData(
                recommendation.getCustomerProfile(),
                candidateProfile
        );
        return toPreparationResponse(recommendation, candidateProfile, event, cardData);
    }

    private ConfirmManualSendResponse toConfirmSendResponse(
            CrmMatchRecommendation rec,
            CrmMatchRecommendationEvent event,
            UUID followUpId,
            Instant followUpDue
    ) {
        return ConfirmManualSendResponse.builder()
                .recommendationId(rec.getId())
                .shareAttemptId(event.getShareAttemptId())
                .status(rec.getCurrentStatus())
                .shareCount(rec.getShareCount())
                .firstSharedAt(rec.getFirstSharedAt())
                .lastSharedAt(rec.getLastSharedAt())
                .followUpScheduledAt(followUpDue)
                .followUpId(followUpId)
                .confirmedAt(event.getEventTimestamp())
                .internalNotes(event.getInternalNotes())
                .build();
    }

    private ConfirmManualSendResponse toConfirmSendResponse(
            CrmMatchRecommendation rec,
            CrmMatchRecommendationEvent event,
            UUID followUpId
    ) {
        Instant due = event.getEventTimestamp().plus(48, ChronoUnit.HOURS);
        return toConfirmSendResponse(rec, event, followUpId, due);
    }

    private CustomerRecommendationHistoryItem toHistoryItem(CrmMatchRecommendation rec) {
        UserProfile candidate = rec.getCandidateProfile();
        ParentProfile parent = candidate.getUserAccount() != null
                ? parentProfileRepository.findByUserAccountId(candidate.getUserAccount().getId()).orElse(null)
                : null;

        String location = null;
        if (parent != null) {
            if (parent.getDistrict() != null && parent.getState() != null) {
                location = parent.getDistrict() + ", " + parent.getState();
            } else if (parent.getDistrict() != null) {
                location = parent.getDistrict();
            } else {
                location = parent.getState();
            }
        }

        return CustomerRecommendationHistoryItem.builder()
                .recommendationId(rec.getId())
                .recommendationBusinessId(rec.getBusinessId())
                .candidateProfileId(candidate.getId())
                .candidateDisplayId(candidate.getDisplayId())
                .candidateBusinessId(candidate.getDisplayId())
                .candidateFirstName(candidate.getCandidateFirstName())
                .candidateAge(candidate.getCandidateAge() != null ? candidate.getCandidateAge().intValue() : null)
                .candidateHeightCm(candidate.getCandidateHeightCm() != null ? candidate.getCandidateHeightCm().intValue() : null)
                .candidateLocation(location)
                .candidateEducation(candidate.getEducation())
                .candidateProfession(candidate.getProfessionTitle() != null ? candidate.getProfessionTitle() : candidate.getProfessionType())
                .currentStatus(rec.getCurrentStatus())
                .shareCount(rec.getShareCount())
                .firstSharedAt(rec.getFirstSharedAt())
                .lastSharedAt(rec.getLastSharedAt())
                .lastFeedbackAt(rec.getLastFeedbackAt())
                .assignedEmployeeId(rec.getAssignedEmployee() != null ? rec.getAssignedEmployee().getId() : null)
                .assignedEmployeeName(rec.getAssignedEmployee() != null ? rec.getAssignedEmployee().getFullName() : null)
                .crmCaseId(rec.getCrmCase() != null ? rec.getCrmCase().getId() : null)
                .crmCaseBusinessId(rec.getCrmCase() != null ? rec.getCrmCase().getBusinessId() : null)
                .nextFollowUpAt(rec.getCrmCase() != null ? rec.getCrmCase().getNextFollowUpAt() : null)
                .canReshare(lifecycleManager.canReshareRecommendation(rec))
                .reshareBlockReason(lifecycleManager.getReshareBlockReasonForRecommendation(rec))
                .build();
    }

    private RecommendationEventTimelineItem toTimelineItem(CrmMatchRecommendationEvent event) {
        return RecommendationEventTimelineItem.builder()
                .eventId(event.getId())
                .eventType(event.getEventType())
                .shareAttemptId(event.getShareAttemptId())
                .actorEmployeeId(event.getActorEmployee() != null ? event.getActorEmployee().getId() : null)
                .actorName(event.getActorName() != null ? event.getActorName()
                        : (event.getActorEmployee() != null ? event.getActorEmployee().getFullName() : null))
                .eventTimestamp(event.getEventTimestamp())
                .previousStatus(event.getPreviousStatus())
                .newStatus(event.getNewStatus())
                .feedbackCategory(event.getFeedbackCategory())
                .structuredRejectionReason(event.getStructuredRejectionReason())
                .internalNotes(event.getInternalNotes())
                .messageSnapshot(event.getMessageSnapshot())
                .metadataJson(event.getMetadataJson())
                .build();
    }

    private void syncMutualPairSafely(CrmMatchRecommendation rec) {
        if (mutualInterestService == null || rec == null) {
            return;
        }
        SideInterestDecision decision = switch (rec.getCurrentStatus()) {
            case INTERESTED -> SideInterestDecision.INTERESTED;
            case NOT_INTERESTED -> SideInterestDecision.REJECTED;
            case MAYBE -> SideInterestDecision.MAYBE;
            case NEED_MORE_INFO -> SideInterestDecision.NEED_MORE_INFO;
            default -> null;
        };
        mutualInterestService.syncFromRecommendationFeedback(rec, decision);
    }
}
