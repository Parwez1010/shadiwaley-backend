package com.shadiwaley.server.rishta.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.application.service.ProfileAvailabilityService;
import com.shadiwaley.server.chat.application.service.FamilyChatService;
import org.springframework.context.annotation.Lazy;
import com.shadiwaley.server.common.exception.InvalidLifecycleTransitionException;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.crm.domain.CrmCaseStatus;
import com.shadiwaley.server.crm.infrastructure.entity.CrmCase;
import com.shadiwaley.server.crm.infrastructure.repository.CrmCaseRepository;
import com.shadiwaley.server.media.domain.MediaReviewStatus;
import com.shadiwaley.server.media.domain.MediaType;
import com.shadiwaley.server.media.infrastructure.repository.MediaFileRepository;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.SideInterestDecision;
import com.shadiwaley.server.notification.application.service.NotificationService;
import com.shadiwaley.server.notification.domain.NotificationType;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.domain.ProfileStatus;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.application.service.ProposalLifecycleService;
import com.shadiwaley.server.proposal.application.service.ProposalMatchScoreService;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalDispatchChannel;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.entity.ProposalStatusHistory;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalStatusHistoryRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.dto.request.CreateRishtaRequest;
import com.shadiwaley.server.rishta.dto.response.RishtaRequestResponse;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import com.shadiwaley.server.security.AuthUser;
import com.shadiwaley.server.subscription.application.service.SubscriptionService;
import com.shadiwaley.server.subscription.domain.SubscriptionFeature;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RishtaRequestService {

    private final RishtaRequestRepository rishtaRequestRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserProfileRepository userProfileRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final MediaFileRepository mediaFileRepository;
    private final AuditLogService auditLogService;
    private final SubscriptionService subscriptionService;

    private final NotificationService notificationService;
    private final FamilyChatService familyChatService;
    private final UserSafetyService userSafetyService;
    private final ProposalRepository proposalRepository;
    private final ProposalStatusHistoryRepository proposalStatusHistoryRepository;
    private final ProposalLifecycleService proposalLifecycleService;
    private final ProposalMatchScoreService proposalMatchScoreService;
    private final CrmCaseRepository crmCaseRepository;
    private final FamilyConsentService familyConsentService;
    private final MutualInterestService mutualInterestService;
    private final com.shadiwaley.server.crm.application.service.CrmCaseHandoffService crmCaseHandoffService;
    private ProfileAvailabilityService profileAvailabilityService;

    @Autowired(required = false)
    public void setProfileAvailabilityService(@Lazy ProfileAvailabilityService profileAvailabilityService) {
        this.profileAvailabilityService = profileAvailabilityService;
    }

    public RishtaRequestService(
            RishtaRequestRepository rishtaRequestRepository,
            UserAccountRepository userAccountRepository,
            UserProfileRepository userProfileRepository,
            ParentProfileRepository parentProfileRepository,
            MediaFileRepository mediaFileRepository,
            AuditLogService auditLogService,
            SubscriptionService subscriptionService,
            NotificationService notificationService,
            FamilyChatService familyChatService,
            UserSafetyService userSafetyService,
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalLifecycleService proposalLifecycleService,
            ProposalMatchScoreService proposalMatchScoreService,
            CrmCaseRepository crmCaseRepository
    ) {
        this(
                rishtaRequestRepository,
                userAccountRepository,
                userProfileRepository,
                parentProfileRepository,
                mediaFileRepository,
                auditLogService,
                subscriptionService,
                notificationService,
                familyChatService,
                userSafetyService,
                proposalRepository,
                proposalStatusHistoryRepository,
                proposalLifecycleService,
                proposalMatchScoreService,
                crmCaseRepository,
                null,
                null
        );
    }

    public RishtaRequestService(
            RishtaRequestRepository rishtaRequestRepository,
            UserAccountRepository userAccountRepository,
            UserProfileRepository userProfileRepository,
            ParentProfileRepository parentProfileRepository,
            MediaFileRepository mediaFileRepository,
            AuditLogService auditLogService,
            SubscriptionService subscriptionService,
            NotificationService notificationService,
            FamilyChatService familyChatService,
            UserSafetyService userSafetyService,
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalLifecycleService proposalLifecycleService,
            ProposalMatchScoreService proposalMatchScoreService,
            CrmCaseRepository crmCaseRepository,
            FamilyConsentService familyConsentService,
            MutualInterestService mutualInterestService
    ) {
        this(
                rishtaRequestRepository,
                userAccountRepository,
                userProfileRepository,
                parentProfileRepository,
                mediaFileRepository,
                auditLogService,
                subscriptionService,
                notificationService,
                familyChatService,
                userSafetyService,
                proposalRepository,
                proposalStatusHistoryRepository,
                proposalLifecycleService,
                proposalMatchScoreService,
                crmCaseRepository,
                familyConsentService,
                mutualInterestService,
                null
        );
    }

    @Autowired
    public RishtaRequestService(
            RishtaRequestRepository rishtaRequestRepository,
            UserAccountRepository userAccountRepository,
            UserProfileRepository userProfileRepository,
            ParentProfileRepository parentProfileRepository,
            MediaFileRepository mediaFileRepository,
            AuditLogService auditLogService,
            SubscriptionService subscriptionService,
            NotificationService notificationService,
            FamilyChatService familyChatService,
            UserSafetyService userSafetyService,
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalLifecycleService proposalLifecycleService,
            ProposalMatchScoreService proposalMatchScoreService,
            CrmCaseRepository crmCaseRepository,
            FamilyConsentService familyConsentService,
            MutualInterestService mutualInterestService,
            com.shadiwaley.server.crm.application.service.CrmCaseHandoffService crmCaseHandoffService
    ) {
        this.rishtaRequestRepository = rishtaRequestRepository;
        this.userAccountRepository = userAccountRepository;
        this.userProfileRepository = userProfileRepository;
        this.parentProfileRepository = parentProfileRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.auditLogService = auditLogService;
        this.subscriptionService = subscriptionService;
        this.notificationService = notificationService;
        this.familyChatService = familyChatService;
        this.userSafetyService = userSafetyService;
        this.proposalRepository = proposalRepository;
        this.proposalStatusHistoryRepository = proposalStatusHistoryRepository;
        this.proposalLifecycleService = proposalLifecycleService;
        this.proposalMatchScoreService = proposalMatchScoreService;
        this.crmCaseRepository = crmCaseRepository;
        this.familyConsentService = familyConsentService;
        this.mutualInterestService = mutualInterestService;
        this.crmCaseHandoffService = crmCaseHandoffService;
    }

    @Transactional
    public void sendRequest(CreateRishtaRequest request) {

        UUID senderUserId = AuthUser.getCurrentUserId();

        subscriptionService.validateFeatureAccess(
                senderUserId,
                SubscriptionFeature.RISHTA_REQUEST
        );

        UserAccount senderUser = getUser(senderUserId);

        UserProfile senderProfile = getProfileByUserId(senderUserId);

        UserProfile receiverProfile = userProfileRepository.findById(request.getReceiverProfileId())
                .orElseThrow(() -> new EntityNotFoundException("Receiver profile not found"));

        UserAccount receiverUser = receiverProfile.getUserAccount();

        validateRequest(senderUser, senderProfile, receiverUser, receiverProfile);

        if (Boolean.FALSE.equals(request.getWaliAuthorizationConfirmed())) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Family / Wali confirmation is required to send a rishta request"
            );
        }

        if (familyConsentService != null) {
            if (familyConsentService.isConsentWithdrawnForProfile(senderProfile)
                    || familyConsentService.isConsentWithdrawnForProfile(receiverProfile)
                    || familyConsentService.isConsentWithdrawnBetween(senderProfile.getId(), receiverProfile.getId())) {
                throw new LifecycleConflictException(
                        "CONSENT_WITHDRAWN",
                        "Cannot send rishta request because family or guardian consent has been withdrawn"
                );
            }
            familyConsentService.requireCompleteParentProfile(senderProfile);
        }

        boolean directExists = rishtaRequestRepository
                .findBySenderUserIdAndReceiverUserIdAndStatusIn(
                        senderUserId,
                        receiverUser.getId(),
                        List.of(
                                RishtaRequestStatus.PENDING,
                                RishtaRequestStatus.ACCEPTED
                        )
                )
                .isPresent();

        if (directExists) {
            throw new LifecycleConflictException(
                    "DUPLICATE_ACTIVE_RISHTA",
                    "You already have an active rishta request with this profile"
            );
        }

        boolean reverseExists = rishtaRequestRepository
                .findBySenderUserIdAndReceiverUserIdAndStatusIn(
                        receiverUser.getId(),
                        senderUserId,
                        List.of(
                                RishtaRequestStatus.PENDING,
                                RishtaRequestStatus.ACCEPTED
                        )
                )
                .isPresent();

        if (reverseExists) {
            throw new LifecycleConflictException(
                    "INCOMING_RISHTA_ALREADY_ACTIVE",
                    "This family has already sent you an active rishta request. Please respond from Received Rishtas."
            );
        }

        List<Proposal> activeProposals = proposalRepository.findActiveByProfilePair(
                senderProfile.getId(),
                receiverProfile.getId(),
                ProposalTransitionPolicy.ACTIVE_STATUSES
        );

        if (!activeProposals.isEmpty()) {
            throw new LifecycleConflictException(
                    "ACTIVE_PROPOSAL_EXISTS",
                    "An active formal proposal already exists with this family. Check your Rishtas section to view or respond."
            );
        }

        RishtaRequest rishta = new RishtaRequest();

        rishta.setSenderUser(senderUser);
        rishta.setReceiverUser(receiverUser);

        rishta.setSenderProfile(senderProfile);
        rishta.setReceiverProfile(receiverProfile);

        rishta.setSenderNote(request.getSenderNote());

        RishtaRequest saved = rishtaRequestRepository.save(rishta);

        FamilyConsentAuthorization senderAuth = null;
        boolean guardianConfirmed = Boolean.TRUE.equals(request.getGuardianConfirmed());
        if (familyConsentService != null) {
            senderAuth = familyConsentService.recordCustomerOrGuardianAuthorization(
                    senderProfile,
                    receiverProfile,
                    senderUserId,
                    guardianConfirmed,
                    request.getGuardianName(),
                    request.getGuardianRelation(),
                    AuthorizedActionType.SEND_RISHTA_REQUEST,
                    "SELF_SERVICE_RISHTA_SEND",
                    null,
                    null,
                    null,
                    saved
            );
        }
        if (mutualInterestService != null) {
            mutualInterestService.syncFromRishtaRequest(
                    saved,
                    SideInterestDecision.INTERESTED,
                    null,
                    senderAuth,
                    senderProfile.getId(),
                    guardianConfirmed ? LifecycleActorType.GUARDIAN : LifecycleActorType.CUSTOMER
            );
        }

        subscriptionService.incrementRishtaUsage(senderUserId);

        auditLogService.record(
                AuditAction.RISHTA_REQUEST_SENT,
                AuditEntityType.RISHTA_REQUEST,
                saved.getId(),
                "Rishta request sent"
        );

        notificationService.create(
                receiverUser.getId(),
                NotificationType.RISHTA_RECEIVED,
                "New rishta request received",
                "A family has shown interest in your profile. Review the request and respond when you are ready.",
                "/rishta/received",
                saved.getId()
        );
    }

    @Transactional(readOnly = true)
    public List<RishtaRequestResponse> getSentRequests() {

        UUID userId = AuthUser.getCurrentUserId();

        return rishtaRequestRepository.findSentWithDetails(userId)
                .stream()
                .map(this::toSentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RishtaRequestResponse> getReceivedRequests() {

        UUID userId = AuthUser.getCurrentUserId();

        return rishtaRequestRepository.findReceivedWithDetails(userId)
                .stream()
                .map(this::toReceivedResponse)
                .toList();
    }

    @Transactional
    public void accept(UUID requestId) {
        accept(requestId, false, null, null, null);
    }

    @Transactional
    public void accept(
            UUID requestId,
            boolean guardianConfirmed,
            String guardianName,
            com.shadiwaley.server.parent.domain.ParentRelation guardianRelation,
            Boolean waliAuthorizationConfirmed
    ) {

        UUID currentUserId = AuthUser.getCurrentUserId();

        RishtaRequest request = getRequest(requestId);

        if (!request.getReceiverUser().getId().equals(currentUserId)) {
            throw new IllegalArgumentException("You are not allowed to accept this request");
        }

        if (userSafetyService.isBlockedBetween(request.getSenderUser().getId(), request.getReceiverUser().getId())) {
            throw new LifecycleConflictException(
                    "RELATIONSHIP_BLOCKED",
                    "Cannot accept rishta request because a safety block exists between families"
            );
        }

        if (request.getStatus() == RishtaRequestStatus.ACCEPTED) {
            return;
        }

        if (request.isPaused()) {
            throw new LifecycleConflictException(
                    "RISHTA_REQUEST_PAUSED",
                    "This request is currently on hold."
            );
        }

        if (request.getStatus() != RishtaRequestStatus.PENDING) {
            throw new InvalidLifecycleTransitionException(
                    "INVALID_RISHTA_TRANSITION",
                    "Only pending requests can be accepted (current status: " + request.getStatus() + ")"
            );
        }

        if (profileAvailabilityService != null
                && request.getSenderProfile() != null
                && request.getReceiverProfile() != null) {
            profileAvailabilityService.assertProfilesAvailableForMatchmaking(
                    request.getSenderProfile().getId(),
                    request.getReceiverProfile().getId(),
                    true
            );
        }

        if (Boolean.FALSE.equals(waliAuthorizationConfirmed)) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Family / Wali confirmation is required to accept a rishta request"
            );
        }

        FamilyConsentAuthorization receiverAuth = null;
        if (familyConsentService != null) {
            if (familyConsentService.isConsentWithdrawnForProfile(request.getSenderProfile())
                    || familyConsentService.isConsentWithdrawnForProfile(request.getReceiverProfile())
                    || familyConsentService.isConsentWithdrawnBetween(
                    request.getSenderProfile().getId(), request.getReceiverProfile().getId())) {
                throw new LifecycleConflictException(
                        "CONSENT_WITHDRAWN",
                        "Cannot accept rishta request because family or guardian consent has been withdrawn"
                );
            }
            familyConsentService.requireCompleteParentProfile(request.getReceiverProfile());
            receiverAuth = familyConsentService.recordCustomerOrGuardianAuthorization(
                    request.getReceiverProfile(),
                    request.getSenderProfile(),
                    currentUserId,
                    guardianConfirmed,
                    guardianName,
                    guardianRelation,
                    AuthorizedActionType.ACCEPT_RISHTA_REQUEST,
                    "SELF_SERVICE_RISHTA_ACCEPT",
                    null,
                    null,
                    null,
                    request
            );
        }

        subscriptionService.validateFeatureAccess(
                request.getSenderUser().getId(),
                SubscriptionFeature.CHAT_ROOM
        );

        Instant now = Instant.now();
        request.setStatus(RishtaRequestStatus.ACCEPTED);
        request.setAcceptedAt(now);
        request.setChatEnabled(true);

        RishtaRequest saved = rishtaRequestRepository.saveAndFlush(request);

        // Phase 1C formal pipeline entry rule: mutually accepted Rishta enters / synchronizes canonical Proposal
        syncOrCreateFormalProposalOnAccept(saved, request.getReceiverUser(), now, receiverAuth);

        if (mutualInterestService != null) {
            mutualInterestService.syncFromRishtaRequest(
                    saved,
                    SideInterestDecision.INTERESTED,
                    SideInterestDecision.INTERESTED,
                    receiverAuth,
                    saved.getReceiverProfile().getId(),
                    guardianConfirmed ? LifecycleActorType.GUARDIAN : LifecycleActorType.CUSTOMER
            );
        }

        familyChatService.createRoomForAcceptedRishta(saved);

        subscriptionService.incrementChatRoomUsage(request.getSenderUser().getId());

        auditLogService.record(
                AuditAction.RISHTA_REQUEST_ACCEPTED,
                AuditEntityType.RISHTA_REQUEST,
                saved.getId(),
                "Rishta request accepted"
        );

        notificationService.create(
                request.getSenderUser().getId(),
                NotificationType.RISHTA_ACCEPTED,
                "Rishta request accepted",
                "Good news. Your rishta request has been accepted. You can now continue the next step with the family.",
                "/rishta/sent",
                request.getId()
        );
    }

    @Transactional
    public void reject(UUID requestId) {
        reject(requestId, null);
    }

    @Transactional
    public void reject(UUID requestId, String reason) {

        UUID currentUserId = AuthUser.getCurrentUserId();

        RishtaRequest request = getRequest(requestId);

        if (!request.getReceiverUser().getId().equals(currentUserId)) {
            throw new IllegalArgumentException("You are not allowed to reject this request");
        }

        if (request.getStatus() == RishtaRequestStatus.REJECTED) {
            return;
        }

        if (request.isPaused()) {
            throw new LifecycleConflictException(
                    "RISHTA_REQUEST_PAUSED",
                    "This request is currently on hold."
            );
        }

        if (request.getStatus() != RishtaRequestStatus.PENDING) {
            throw new InvalidLifecycleTransitionException(
                    "INVALID_RISHTA_TRANSITION",
                    "Only pending requests can be rejected (current status: " + request.getStatus() + ")"
            );
        }

        request.setStatus(RishtaRequestStatus.REJECTED);
        request.setRejectedAt(Instant.now());

        RishtaRequest saved = rishtaRequestRepository.saveAndFlush(request);
        syncLinkedProposalOnCustomerAction(saved, ProposalStatus.REJECTED, reason, request.getReceiverUser());
        if (mutualInterestService != null) {
            mutualInterestService.syncFromRishtaRequest(
                    saved,
                    null,
                    SideInterestDecision.REJECTED,
                    null,
                    saved.getReceiverProfile().getId(),
                    LifecycleActorType.CUSTOMER
            );
        }

        auditLogService.record(
                AuditAction.RISHTA_REQUEST_REJECTED,
                AuditEntityType.RISHTA_REQUEST,
                request.getId(),
                "Rishta request rejected"
        );

        notificationService.create(
                request.getSenderUser().getId(),
                NotificationType.RISHTA_REJECTED,
                "Rishta request not accepted",
                "This family is not moving forward right now. Keep your profile active so we can help you find better matches.",
                "/rishta/sent",
                request.getId()
        );
    }

    private void validateRequest(
            UserAccount senderUser,
            UserProfile senderProfile,
            UserAccount receiverUser,
            UserProfile receiverProfile
    ) {

        if (senderUser.getId().equals(receiverUser.getId())) {
            throw new IllegalArgumentException("You cannot send rishta request to yourself");
        }

        if (senderProfile.getProfileStatus() != ProfileStatus.LIVE) {
            throw new IllegalArgumentException("Your profile must be live before sending rishta requests");
        }

        if (receiverProfile.getProfileStatus() != ProfileStatus.LIVE) {
            throw new IllegalArgumentException("Receiver profile is not available");
        }

        if (senderUser.getSide() == receiverUser.getSide()) {
            throw new IllegalArgumentException("Rishta requests are allowed only between opposite profile types");
        }

        if (userSafetyService.isBlockedBetween(senderUser.getId(), receiverUser.getId())) {
            throw new IllegalArgumentException("You cannot send a rishta request to this family");
        }

        if (profileAvailabilityService != null) {
            profileAvailabilityService.assertProfilesAvailableForMatchmaking(
                    senderProfile.getId(),
                    receiverProfile.getId(),
                    true
            );
        }
    }

    private RishtaRequestResponse toSentResponse(RishtaRequest request) {

        UserProfile profile = request.getReceiverProfile();

        ParentProfile parent = parentProfileRepository
                .findByUserAccountId(profile.getUserAccount().getId())
                .orElseThrow(() -> new EntityNotFoundException("Parent profile not found"));

        return RishtaRequestResponse.builder()
                .requestId(request.getId())
                .profileId(profile.getId())
                .displayId(profile.getDisplayId())
                .candidateFirstName(profile.getCandidateFirstName())
                .candidateAge(profile.getCandidateAge())
                .district(parent.getDistrict())
                .state(parent.getState())
                .professionTitle(profile.getProfessionTitle())
                .education(profile.getEducation())
                .hasApprovedPhoto(hasApprovedProfilePhoto(profile.getId()))
                .status(request.getStatus())
                .paused(request.isPaused())
                .holdNotice(request.isPaused() ? "This request is currently on hold." : null)
                .senderNote(request.getSenderNote())
                .chatEnabled(request.isChatEnabled() && !request.isPaused())
                .createdAt(request.getCreatedAt())
                .build();
    }

    private RishtaRequestResponse toReceivedResponse(RishtaRequest request) {

        UserProfile profile = request.getSenderProfile();

        ParentProfile parent = parentProfileRepository
                .findByUserAccountId(profile.getUserAccount().getId())
                .orElseThrow(() -> new EntityNotFoundException("Parent profile not found"));

        return RishtaRequestResponse.builder()
                .requestId(request.getId())
                .profileId(profile.getId())
                .displayId(profile.getDisplayId())
                .candidateFirstName(profile.getCandidateFirstName())
                .candidateAge(profile.getCandidateAge())
                .district(parent.getDistrict())
                .state(parent.getState())
                .professionTitle(profile.getProfessionTitle())
                .education(profile.getEducation())
                .hasApprovedPhoto(hasApprovedProfilePhoto(profile.getId()))
                .status(request.getStatus())
                .paused(request.isPaused())
                .holdNotice(request.isPaused() ? "This request is currently on hold." : null)
                .senderNote(request.getSenderNote())
                .chatEnabled(request.isChatEnabled() && !request.isPaused())
                .createdAt(request.getCreatedAt())
                .build();
    }

    private boolean hasApprovedProfilePhoto(UUID profileId) {
        return mediaFileRepository
                .findByUserProfileIdAndMediaTypeAndPrimaryTrueAndDeletedFalse(
                        profileId,
                        MediaType.PROFILE_PHOTO
                )
                .filter(media -> media.getReviewStatus() == MediaReviewStatus.APPROVED)
                .isPresent();
    }

    private UserAccount getUser(UUID userId) {
        return userAccountRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
    }

    private UserProfile getProfileByUserId(UUID userId) {
        return userProfileRepository.findByUserAccountId(userId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found"));
    }

    private RishtaRequest getRequest(UUID requestId) {
        return rishtaRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Rishta request not found"));
    }

    @Transactional
    public void cancel(UUID requestId) {
        cancel(requestId, null);
    }

    @Transactional
    public void cancel(UUID requestId, String reason) {

        UUID currentUserId = AuthUser.getCurrentUserId();

        RishtaRequest request = getRequest(requestId);

        if (!request.getSenderUser().getId().equals(currentUserId)) {
            throw new IllegalArgumentException("You are not allowed to cancel this request");
        }

        if (request.getStatus() == RishtaRequestStatus.CANCELLED) {
            return;
        }

        if (request.isPaused()) {
            throw new LifecycleConflictException(
                    "RISHTA_REQUEST_PAUSED",
                    "This request is currently on hold."
            );
        }

        if (request.getStatus() != RishtaRequestStatus.PENDING) {
            throw new InvalidLifecycleTransitionException(
                    "INVALID_RISHTA_TRANSITION",
                    "Only pending requests can be cancelled (current status: " + request.getStatus() + ")"
            );
        }

        request.setStatus(RishtaRequestStatus.CANCELLED);
        request.setCancelledAt(Instant.now());

        RishtaRequest saved = rishtaRequestRepository.saveAndFlush(request);
        syncLinkedProposalOnCustomerAction(saved, ProposalStatus.CANCELLED, reason, request.getSenderUser());
        if (mutualInterestService != null) {
            mutualInterestService.syncFromRishtaRequest(
                    saved,
                    SideInterestDecision.WITHDRAWN,
                    null,
                    null,
                    saved.getSenderProfile().getId(),
                    LifecycleActorType.CUSTOMER
            );
        }

        auditLogService.record(
                AuditAction.RISHTA_REQUEST_CANCELLED,
                AuditEntityType.RISHTA_REQUEST,
                request.getId(),
                "Rishta request cancelled"
        );

        notificationService.create(
                request.getReceiverUser().getId(),
                NotificationType.RISHTA_CANCELLED,
                "Rishta request cancelled",
                "A rishta request was cancelled by the sender.",
                "/rishta/received",
                request.getId()
        );
    }

    private void syncOrCreateFormalProposalOnAccept(
            RishtaRequest savedRequest,
            UserAccount receiverUser,
            Instant now,
            FamilyConsentAuthorization receiverAuth
    ) {
        Proposal existing = proposalRepository.findByRishtaRequestId(savedRequest.getId())
                .or(() -> proposalRepository.findActiveByProfilePair(
                        savedRequest.getSenderProfile().getId(),
                        savedRequest.getReceiverProfile().getId(),
                        ProposalTransitionPolicy.ACTIVE_STATUSES
                ).stream().findFirst())
                .orElse(null);

        String receiverLabel = resolveCustomerDisplayName(receiverUser, savedRequest.getReceiverProfile());

        if (existing != null) {
            if (existing.isPaused()) {
                throw new LifecycleConflictException("PROPOSAL_ON_HOLD", "This request is currently on hold.");
            }
            if (existing.getRishtaRequest() == null) {
                existing.setRishtaRequest(savedRequest);
            }
            if (existing.getCrmCase() == null && crmCaseHandoffService != null) {
                crmCaseHandoffService.ensurePrimaryCaseForProposal(
                        existing,
                        null,
                        null,
                        true,
                        "CUSTOMER_RISHTA",
                        "Primary CRM case auto-created for customer-originated rishta " + savedRequest.getBusinessId()
                );
            }
            if (existing.getStatus() != ProposalStatus.ACCEPTED) {
                proposalLifecycleService.applyTransition(
                        existing,
                        ProposalLifecycleService.TransitionCommand.builder()
                                .proposalId(existing.getId())
                                .targetStatus(ProposalStatus.ACCEPTED)
                                .note("Customer accepted rishta request")
                                .actorType(LifecycleActorType.CUSTOMER)
                                .actorUser(receiverUser)
                                .actorDisplayName(receiverLabel)
                                .pipelineContext(false)
                                .syncLinkedRishtaRequest(false)
                                .actorAuthorization(receiverAuth)
                                .build()
                );
            } else {
                proposalRepository.save(existing);
                if (profileAvailabilityService != null) {
                    profileAvailabilityService.lockPairAndPauseOthersOnAccepted(
                            existing,
                            LifecycleActorType.CUSTOMER,
                            null,
                            receiverLabel,
                            false,
                            null
                    );
                }
            }
            return;
        }

        CrmCase existingCrmCase = findExistingActiveCaseForPair(
                savedRequest.getSenderUser().getId(),
                savedRequest.getReceiverUser().getId()
        );

        int matchScore = proposalMatchScoreService.calculate(
                savedRequest.getSenderProfile(),
                savedRequest.getReceiverProfile()
        ).getScore();

        String senderLabel = resolveCustomerDisplayName(savedRequest.getSenderUser(), savedRequest.getSenderProfile());

        Proposal proposal = new Proposal();
        proposal.setFromProfile(savedRequest.getSenderProfile());
        proposal.setToProfile(savedRequest.getReceiverProfile());
        proposal.setCrmCase(existingCrmCase);
        proposal.setRishtaRequest(savedRequest);
        proposal.setStatus(ProposalStatus.ACCEPTED);
        proposal.setDispatchChannel(ProposalDispatchChannel.IN_APP);
        proposal.setSourceType(ProposalSourceType.CUSTOMER_RISHTA);
        proposal.setNote(savedRequest.getSenderNote());
        proposal.setMatchScore(matchScore);
        proposal.setShareProfilePhoto(false);
        proposal.setDispatchedByEmployee(null);
        proposal.setDispatchedByName(senderLabel);
        proposal.setDispatchedAt(savedRequest.getCreatedAt() != null ? savedRequest.getCreatedAt() : now);
        proposal.setLastUpdatedByEmployee(null);
        proposal.setLastUpdatedByUser(receiverUser);
        proposal.setLastUpdatedByActorType(LifecycleActorType.CUSTOMER);
        proposal.setLastUpdatedByName(receiverLabel);
        proposal.setLastStatusAt(now);
        proposal.setLastUpdatedAt(now);

        if (crmCaseHandoffService != null) {
            existingCrmCase = crmCaseHandoffService.ensurePrimaryCaseForProposal(
                    proposal,
                    null,
                    null,
                    true,
                    "CUSTOMER_RISHTA",
                    "Primary CRM case auto-created for customer-originated rishta " + savedRequest.getBusinessId()
            );
        }

        Proposal savedProposal = proposalRepository.saveAndFlush(proposal);

        if (profileAvailabilityService != null) {
            profileAvailabilityService.lockPairAndPauseOthersOnAccepted(
                    savedProposal,
                    LifecycleActorType.CUSTOMER,
                    null,
                    receiverLabel,
                    false,
                    null
            );
        }

        ProposalStatusHistory sentHistory = new ProposalStatusHistory();
        sentHistory.setProposal(savedProposal);
        sentHistory.setStatus(ProposalStatus.SENT);
        sentHistory.setNote(savedRequest.getSenderNote() != null && !savedRequest.getSenderNote().isBlank()
                ? savedRequest.getSenderNote()
                : "Customer sent rishta request");
        sentHistory.setActorType(LifecycleActorType.CUSTOMER);
        sentHistory.setActorEmployee(null);
        sentHistory.setActorUser(savedRequest.getSenderUser());
        sentHistory.setActorName(senderLabel);
        sentHistory.setCreatedAt(savedRequest.getCreatedAt() != null ? savedRequest.getCreatedAt() : now);
        proposalStatusHistoryRepository.save(sentHistory);

        ProposalStatusHistory acceptedHistory = new ProposalStatusHistory();
        acceptedHistory.setProposal(savedProposal);
        acceptedHistory.setStatus(ProposalStatus.ACCEPTED);
        acceptedHistory.setNote("Mutually accepted through customer portal (" + savedRequest.getBusinessId() + ")");
        acceptedHistory.setActorType(LifecycleActorType.CUSTOMER);
        acceptedHistory.setActorEmployee(null);
        acceptedHistory.setActorUser(receiverUser);
        acceptedHistory.setActorName(receiverLabel);
        acceptedHistory.setCreatedAt(now);
        proposalStatusHistoryRepository.save(acceptedHistory);

        if (existingCrmCase != null) {
            proposalLifecycleService.syncCrmCaseWithProposalStatus(
                    existingCrmCase,
                    ProposalStatus.ACCEPTED,
                    "Customer accepted rishta " + savedProposal.getBusinessId()
            );
        }
    }

    private void syncLinkedProposalOnCustomerAction(
            RishtaRequest savedRequest,
            ProposalStatus targetStatus,
            String reason,
            UserAccount actorUser
    ) {
        proposalRepository.findByRishtaRequestId(savedRequest.getId()).ifPresent(proposal -> {
            if (proposal.getStatus() == targetStatus || !ProposalTransitionPolicy.ACTIVE_STATUSES.contains(proposal.getStatus())) {
                return;
            }
            UserProfile actorProfile = actorUser.getId().equals(savedRequest.getSenderUser().getId())
                    ? savedRequest.getSenderProfile()
                    : savedRequest.getReceiverProfile();
            proposalLifecycleService.applyTransition(
                    proposal,
                    ProposalLifecycleService.TransitionCommand.builder()
                            .proposalId(proposal.getId())
                            .targetStatus(targetStatus)
                            .note(reason != null && !reason.isBlank()
                                    ? reason
                                    : "Updated from customer rishta action")
                            .actorType(LifecycleActorType.CUSTOMER)
                            .actorUser(actorUser)
                            .actorDisplayName(resolveCustomerDisplayName(actorUser, actorProfile))
                            .pipelineContext(false)
                            .syncLinkedRishtaRequest(false)
                            .build()
            );
        });
    }

    private CrmCase findExistingActiveCaseForPair(UUID senderUserId, UUID receiverUserId) {
        List<CrmCaseStatus> activeStatuses = List.of(
                CrmCaseStatus.OPEN,
                CrmCaseStatus.IN_PROGRESS,
                CrmCaseStatus.WAITING_FOR_FAMILY,
                CrmCaseStatus.WAITING_FOR_INTERNAL_REVIEW
        );
        return crmCaseRepository.findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(senderUserId, activeStatuses)
                .or(() -> crmCaseRepository.findTopByUserAccountIdAndStatusInOrderByUpdatedAtDesc(receiverUserId, activeStatuses))
                .orElse(null);
    }

    private String resolveCustomerDisplayName(UserAccount account, UserProfile profile) {
        if (profile != null && profile.getCandidateFirstName() != null && !profile.getCandidateFirstName().isBlank()) {
            return profile.getCandidateFirstName().trim() + " Family";
        }
        if (account != null && account.getPhone() != null) {
            return "Family (" + account.getPhone() + ")";
        }
        return "Customer";
    }
}