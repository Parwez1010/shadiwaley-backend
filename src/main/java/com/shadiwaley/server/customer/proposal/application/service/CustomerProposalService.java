package com.shadiwaley.server.customer.proposal.application.service;

import com.shadiwaley.server.chat.application.service.FamilyChatService;
import com.shadiwaley.server.chat.domain.ChatRoomStatus;
import com.shadiwaley.server.chat.infrastructure.entity.FamilyChatRoom;
import com.shadiwaley.server.chat.infrastructure.repository.FamilyChatRoomRepository;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.customer.proposal.dto.request.CustomerProposalActionRequest;
import com.shadiwaley.server.customer.proposal.dto.request.SendCustomerProposalRequest;
import com.shadiwaley.server.customer.proposal.dto.response.*;
import com.shadiwaley.server.media.application.service.MediaService;
import com.shadiwaley.server.media.dto.AuthorizedPhotoResponse;
import com.shadiwaley.server.milestone.application.service.RelationshipMilestoneService;
import com.shadiwaley.server.milestone.domain.RelationshipFamilySide;
import com.shadiwaley.server.milestone.domain.RelationshipStageResolver;
import com.shadiwaley.server.milestone.dto.response.CustomerRelationshipMilestoneResponse;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.mutualinterest.infrastructure.entity.MatchInterestPair;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.application.service.ProposalLifecycleService;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.entity.ProposalStatusHistory;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalStatusHistoryRepository;
import com.shadiwaley.server.rishta.application.service.RishtaRequestService;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.dto.request.CreateRishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import com.shadiwaley.server.safety.application.service.UserSafetyService;
import com.shadiwaley.server.security.AuthUser;
import com.shadiwaley.server.subscription.application.service.SubscriptionService;
import com.shadiwaley.server.subscription.domain.SubscriptionFeature;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import com.shadiwaley.server.user.infrastructure.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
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
@Transactional(readOnly = true)
public class CustomerProposalService {

    private final RishtaRequestRepository rishtaRequestRepository;
    private final FamilyChatRoomRepository familyChatRoomRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final RishtaRequestService rishtaRequestService;
    private final ProposalRepository proposalRepository;
    private final ProposalStatusHistoryRepository proposalStatusHistoryRepository;
    private final ProposalLifecycleService proposalLifecycleService;
    private final FamilyChatService familyChatService;
    private final SubscriptionService subscriptionService;
    private final UserAccountRepository userAccountRepository;
    private final UserSafetyService userSafetyService;
    private final FamilyConsentService familyConsentService;
    private final MutualInterestService mutualInterestService;
    private final MediaService mediaService;
    private RelationshipMilestoneService relationshipMilestoneService;

    @Autowired(required = false)
    public void setRelationshipMilestoneService(@Lazy RelationshipMilestoneService relationshipMilestoneService) {
        this.relationshipMilestoneService = relationshipMilestoneService;
    }

    public CustomerProposalService(
            RishtaRequestRepository rishtaRequestRepository,
            FamilyChatRoomRepository familyChatRoomRepository,
            ParentProfileRepository parentProfileRepository,
            RishtaRequestService rishtaRequestService,
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalLifecycleService proposalLifecycleService,
            FamilyChatService familyChatService,
            SubscriptionService subscriptionService,
            UserAccountRepository userAccountRepository
    ) {
        this(
                rishtaRequestRepository,
                familyChatRoomRepository,
                parentProfileRepository,
                rishtaRequestService,
                proposalRepository,
                proposalStatusHistoryRepository,
                proposalLifecycleService,
                familyChatService,
                subscriptionService,
                userAccountRepository,
                null,
                null,
                null,
                null
        );
    }

    @Autowired
    public CustomerProposalService(
            RishtaRequestRepository rishtaRequestRepository,
            FamilyChatRoomRepository familyChatRoomRepository,
            ParentProfileRepository parentProfileRepository,
            RishtaRequestService rishtaRequestService,
            ProposalRepository proposalRepository,
            ProposalStatusHistoryRepository proposalStatusHistoryRepository,
            ProposalLifecycleService proposalLifecycleService,
            FamilyChatService familyChatService,
            SubscriptionService subscriptionService,
            UserAccountRepository userAccountRepository,
            UserSafetyService userSafetyService,
            FamilyConsentService familyConsentService,
            MutualInterestService mutualInterestService,
            MediaService mediaService
    ) {
        this.rishtaRequestRepository = rishtaRequestRepository;
        this.familyChatRoomRepository = familyChatRoomRepository;
        this.parentProfileRepository = parentProfileRepository;
        this.rishtaRequestService = rishtaRequestService;
        this.proposalRepository = proposalRepository;
        this.proposalStatusHistoryRepository = proposalStatusHistoryRepository;
        this.proposalLifecycleService = proposalLifecycleService;
        this.familyChatService = familyChatService;
        this.subscriptionService = subscriptionService;
        this.userAccountRepository = userAccountRepository;
        this.userSafetyService = userSafetyService;
        this.familyConsentService = familyConsentService;
        this.mutualInterestService = mutualInterestService;
        this.mediaService = mediaService;
    }

    public CustomerProposalSummaryResponse getSummary() {
        UUID userId = AuthUser.getCurrentActorId();

        List<CustomerProposalItemResponse> sentItems = collectUserItems(userId, true, null);
        List<CustomerProposalItemResponse> receivedItems = collectUserItems(userId, false, null);

        long sentPending = sentItems.stream()
                .filter(i -> i.getStatus() == RishtaRequestStatus.PENDING)
                .count();

        long receivedPending = receivedItems.stream()
                .filter(i -> i.getStatus() == RishtaRequestStatus.PENDING)
                .count();

        List<CustomerProposalItemResponse> combined = new ArrayList<>(sentItems.size() + receivedItems.size());
        combined.addAll(sentItems);
        combined.addAll(receivedItems);

        long accepted = combined.stream()
                .filter(i -> i.getStatus() == RishtaRequestStatus.ACCEPTED)
                .count();

        long rejected = combined.stream()
                .filter(i -> i.getStatus() == RishtaRequestStatus.REJECTED)
                .count();

        long expired = combined.stream()
                .filter(i -> i.getStatus() == RishtaRequestStatus.EXPIRED)
                .count();

        long activeChats = familyChatRoomRepository
                .findByBoyUserIdOrGirlUserIdOrderByUpdatedAtDesc(userId, userId)
                .stream()
                .filter(room -> room.getStatus() == ChatRoomStatus.ACTIVE)
                .count();

        return CustomerProposalSummaryResponse.builder()
                .sentTotal(sentItems.size())
                .receivedTotal(receivedItems.size())
                .sentPending(sentPending)
                .receivedPending(receivedPending)
                .accepted(accepted)
                .rejected(rejected)
                .expired(expired)
                .activeChats(activeChats)
                .build();
    }

    public CustomerProposalPageResponse getSent(
            int page,
            int size,
            RishtaRequestStatus status
    ) {
        UUID userId = AuthUser.getCurrentActorId();
        List<CustomerProposalItemResponse> all = collectUserItems(userId, true, status);
        return toPageResponse(all, page, size);
    }

    public CustomerProposalPageResponse getReceived(
            int page,
            int size,
            RishtaRequestStatus status
    ) {
        UUID userId = AuthUser.getCurrentActorId();
        List<CustomerProposalItemResponse> all = collectUserItems(userId, false, status);
        return toPageResponse(all, page, size);
    }

    public CustomerProposalPageResponse getAccepted(int page, int size) {
        UUID userId = AuthUser.getCurrentActorId();
        List<CustomerProposalItemResponse> sentAccepted = collectUserItems(userId, true, RishtaRequestStatus.ACCEPTED);
        List<CustomerProposalItemResponse> receivedAccepted = collectUserItems(userId, false, RishtaRequestStatus.ACCEPTED);

        Map<UUID, CustomerProposalItemResponse> deduped = new LinkedHashMap<>();
        for (CustomerProposalItemResponse item : receivedAccepted) {
            deduped.put(item.getRequestId(), item);
        }
        for (CustomerProposalItemResponse item : sentAccepted) {
            deduped.putIfAbsent(item.getRequestId(), item);
        }

        List<CustomerProposalItemResponse> sorted = deduped.values().stream()
                .sorted(Comparator.comparing(
                        CustomerProposalItemResponse::getUpdatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();

        return toPageResponse(sorted, page, size);
    }

    public CustomerProposalDetailResponse getDetail(UUID requestId) {
        UUID userId = AuthUser.getCurrentActorId();

        Optional<RishtaRequest> maybeRequest = rishtaRequestRepository.findByIdWithDetails(requestId);
        if (maybeRequest.isPresent()) {
            RishtaRequest request = maybeRequest.get();
            boolean owner = request.getSenderUser().getId().equals(userId)
                    || request.getReceiverUser().getId().equals(userId);
            if (!owner) {
                throw new AccessDeniedException("You are not allowed to access this proposal");
            }
            boolean sentView = request.getSenderUser().getId().equals(userId);
            Proposal linkedProposal = proposalRepository.findByRishtaRequestId(request.getId()).orElse(null);
            CustomerProposalItemResponse item = toItemFromRishta(request, linkedProposal, sentView);
            List<CustomerProposalStatusHistoryItem> history = buildCustomerSafeHistory(
                    linkedProposal,
                    request,
                    request.getSenderUser().getId(),
                    request.getReceiverUser().getId(),
                    userId
            );

            List<AuthorizedPhotoResponse> photos = resolveAuthorizedPhotos(userId, item);

            return CustomerProposalDetailResponse.builder()
                    .proposal(item)
                    .fullProfileAvailableMessage(resolveCustomerDetailMessage(item))
                    .statusHistory(history)
                    .authorizedPhotos(photos)
                    .milestones(linkedProposal != null && relationshipMilestoneService != null
                            ? relationshipMilestoneService.getCustomerView(linkedProposal.getId())
                            : null)
                    .build();
        }

        Proposal proposal = proposalRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        UUID fromUserId = proposal.getFromProfile().getUserAccount().getId();
        UUID toUserId = proposal.getToProfile().getUserAccount().getId();
        boolean owner = fromUserId.equals(userId) || toUserId.equals(userId);
        if (!owner) {
            throw new AccessDeniedException("You are not allowed to access this proposal");
        }

        boolean sentView = fromUserId.equals(userId);
        CustomerProposalItemResponse item = toItemFromProposal(proposal, sentView);
        List<CustomerProposalStatusHistoryItem> history = buildCustomerSafeHistory(
                proposal,
                proposal.getRishtaRequest(),
                fromUserId,
                toUserId,
                userId
        );

        List<AuthorizedPhotoResponse> photos = resolveAuthorizedPhotos(userId, item);

        return CustomerProposalDetailResponse.builder()
                .proposal(item)
                .fullProfileAvailableMessage(resolveCustomerDetailMessage(item))
                .statusHistory(history)
                .authorizedPhotos(photos)
                .milestones(relationshipMilestoneService != null
                        ? relationshipMilestoneService.getCustomerView(proposal.getId())
                        : null)
                .build();
    }

    @Transactional
    public CustomerProposalDetailResponse accept(UUID requestId) {
        return accept(requestId, (CustomerProposalActionRequest) null);
    }

    @Transactional
    public CustomerProposalDetailResponse accept(UUID requestId, String reason) {
        CustomerProposalActionRequest req = new CustomerProposalActionRequest();
        req.setReason(reason);
        return accept(requestId, req);
    }

    @Transactional
    public CustomerProposalDetailResponse accept(UUID requestId, CustomerProposalActionRequest actionRequest) {
        String reason = actionRequest != null ? actionRequest.getReason() : null;
        boolean guardianConfirmed = actionRequest != null && Boolean.TRUE.equals(actionRequest.getGuardianConfirmed());
        Boolean waliConfirmed = actionRequest != null ? actionRequest.getWaliAuthorizationConfirmed() : null;
        String guardianName = actionRequest != null ? actionRequest.getGuardianName() : null;
        com.shadiwaley.server.parent.domain.ParentRelation guardianRelation =
                actionRequest != null ? actionRequest.getGuardianRelation() : null;

        if (rishtaRequestRepository.existsById(requestId)) {
            rishtaRequestService.accept(requestId, guardianConfirmed, guardianName, guardianRelation, waliConfirmed);
            return getDetail(requestId);
        }

        UUID currentUserId = AuthUser.getCurrentActorId();
        Proposal proposal = proposalRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        if (!proposal.getToProfile().getUserAccount().getId().equals(currentUserId)) {
            throw new AccessDeniedException("Only the receiving family can accept this proposal");
        }

        if (proposal.isPaused()) {
            throw new LifecycleConflictException("PROPOSAL_ON_HOLD", "This proposal is currently on hold.");
        }

        if (userSafetyService != null && userSafetyService.isBlockedBetween(
                proposal.getFromProfile().getUserAccount().getId(),
                currentUserId
        )) {
            throw new LifecycleConflictException("RELATIONSHIP_BLOCKED", "Cannot accept proposal due to a safety block");
        }

        if (Boolean.FALSE.equals(waliConfirmed)) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Family / Wali confirmation is required to accept this proposal"
            );
        }

        UserAccount currentUser = userAccountRepository.findById(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));

        FamilyConsentAuthorization actorAuth = null;
        if (familyConsentService != null) {
            if (familyConsentService.isConsentWithdrawnForProfile(proposal.getFromProfile())
                    || familyConsentService.isConsentWithdrawnForProfile(proposal.getToProfile())
                    || familyConsentService.isConsentWithdrawnBetween(
                    proposal.getFromProfile().getId(), proposal.getToProfile().getId())) {
                throw new LifecycleConflictException(
                        "CONSENT_WITHDRAWN",
                        "Cannot accept proposal because family or guardian consent has been withdrawn"
                );
            }
            familyConsentService.requireCompleteParentProfile(proposal.getToProfile());
            actorAuth = familyConsentService.recordCustomerOrGuardianAuthorization(
                    proposal.getToProfile(),
                    proposal.getFromProfile(),
                    currentUserId,
                    guardianConfirmed,
                    guardianName,
                    guardianRelation,
                    AuthorizedActionType.ACCEPT_RISHTA_REQUEST,
                    "SELF_SERVICE_PROPOSAL_ACCEPT",
                    null,
                    null,
                    proposal,
                    proposal.getRishtaRequest()
            );
        }

        ProposalLifecycleService.TransitionResult result = proposalLifecycleService.applyTransition(
                proposal,
                ProposalLifecycleService.TransitionCommand.builder()
                        .proposalId(proposal.getId())
                        .targetStatus(ProposalStatus.ACCEPTED)
                        .note(reason != null && !reason.isBlank() ? reason : "Accepted by receiving family")
                        .actorType(guardianConfirmed ? LifecycleActorType.GUARDIAN : LifecycleActorType.CUSTOMER)
                        .actorUser(currentUser)
                        .actorDisplayName(resolveCustomerDisplayName(currentUser, proposal.getToProfile()))
                        .pipelineContext(false)
                        .syncLinkedRishtaRequest(true)
                        .actorAuthorization(actorAuth)
                        .build()
        );

        ensureLinkedRishtaAndChatOnProposalAccept(result.proposal());

        return getDetail(requestId);
    }

    @Transactional
    public CustomerProposalDetailResponse reject(UUID requestId) {
        return reject(requestId, null);
    }

    @Transactional
    public CustomerProposalDetailResponse reject(UUID requestId, String reason) {
        if (rishtaRequestRepository.existsById(requestId)) {
            rishtaRequestService.reject(requestId, reason);
            return getDetail(requestId);
        }

        UUID currentUserId = AuthUser.getCurrentActorId();
        Proposal proposal = proposalRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        if (!proposal.getToProfile().getUserAccount().getId().equals(currentUserId)) {
            throw new AccessDeniedException("Only the receiving family can decline this proposal");
        }

        UserAccount currentUser = userAccountRepository.findById(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));

        proposalLifecycleService.applyTransition(
                proposal,
                ProposalLifecycleService.TransitionCommand.builder()
                        .proposalId(proposal.getId())
                        .targetStatus(ProposalStatus.REJECTED)
                        .note(reason != null && !reason.isBlank() ? reason : "Declined by receiving family")
                        .actorType(LifecycleActorType.CUSTOMER)
                        .actorUser(currentUser)
                        .actorDisplayName(resolveCustomerDisplayName(currentUser, proposal.getToProfile()))
                        .pipelineContext(false)
                        .syncLinkedRishtaRequest(true)
                        .build()
        );

        return getDetail(requestId);
    }

    @Transactional
    public CustomerProposalDetailResponse cancel(UUID requestId) {
        return cancel(requestId, null);
    }

    @Transactional
    public CustomerProposalDetailResponse cancel(UUID requestId, String reason) {
        if (rishtaRequestRepository.existsById(requestId)) {
            rishtaRequestService.cancel(requestId, reason);
            return getDetail(requestId);
        }

        UUID currentUserId = AuthUser.getCurrentActorId();
        Proposal proposal = proposalRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Proposal not found"));

        if (!proposal.getFromProfile().getUserAccount().getId().equals(currentUserId)) {
            throw new AccessDeniedException("Only the sending family can withdraw this proposal");
        }

        UserAccount currentUser = userAccountRepository.findById(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));

        String cancelNote = reason != null && !reason.isBlank()
                ? reason
                : "Withdrawn by sending family";

        proposalLifecycleService.applyTransition(
                proposal,
                ProposalLifecycleService.TransitionCommand.builder()
                        .proposalId(proposal.getId())
                        .targetStatus(ProposalStatus.CANCELLED)
                        .note(cancelNote)
                        .actorType(LifecycleActorType.CUSTOMER)
                        .actorUser(currentUser)
                        .actorDisplayName(resolveCustomerDisplayName(currentUser, proposal.getFromProfile()))
                        .pipelineContext(false)
                        .syncLinkedRishtaRequest(true)
                        .build()
        );

        return getDetail(requestId);
    }

    @Transactional
    public void sendProposal(SendCustomerProposalRequest request) {
        CreateRishtaRequest rishtaRequest = new CreateRishtaRequest();
        rishtaRequest.setReceiverProfileId(request.getTargetProfileId());
        rishtaRequest.setSenderNote(request.getNote());
        rishtaRequest.setWaliAuthorizationConfirmed(request.getWaliAuthorizationConfirmed());
        rishtaRequest.setGuardianConfirmed(request.getGuardianConfirmed());
        rishtaRequest.setGuardianName(request.getGuardianName());
        rishtaRequest.setGuardianRelation(request.getGuardianRelation());

        rishtaRequestService.sendRequest(rishtaRequest);
    }

    private void ensureLinkedRishtaAndChatOnProposalAccept(Proposal proposal) {
        if (proposal.getRishtaRequest() != null) {
            if (proposal.getRishtaRequest().getStatus() == RishtaRequestStatus.ACCEPTED) {
                familyChatService.createRoomForAcceptedRishta(proposal.getRishtaRequest());
            }
            return;
        }

        UserAccount senderUser = proposal.getFromProfile().getUserAccount();
        UserAccount receiverUser = proposal.getToProfile().getUserAccount();

        RishtaRequest existing = rishtaRequestRepository
                .findBySenderUserIdAndReceiverUserIdAndStatusIn(
                        senderUser.getId(),
                        receiverUser.getId(),
                        List.of(RishtaRequestStatus.PENDING, RishtaRequestStatus.ACCEPTED)
                )
                .or(() -> rishtaRequestRepository.findBySenderUserIdAndReceiverUserIdAndStatusIn(
                        receiverUser.getId(),
                        senderUser.getId(),
                        List.of(RishtaRequestStatus.PENDING, RishtaRequestStatus.ACCEPTED)
                ))
                .orElse(null);

        Instant now = Instant.now();
        boolean chatEntitled = hasChatFeature(senderUser.getId());

        if (existing == null) {
            RishtaRequest bridged = new RishtaRequest();
            bridged.setSenderUser(senderUser);
            bridged.setReceiverUser(receiverUser);
            bridged.setSenderProfile(proposal.getFromProfile());
            bridged.setReceiverProfile(proposal.getToProfile());
            bridged.setStatus(RishtaRequestStatus.ACCEPTED);
            bridged.setAcceptedAt(now);
            bridged.setSenderNote(proposal.getNote());
            bridged.setChatEnabled(chatEntitled);
            existing = rishtaRequestRepository.saveAndFlush(bridged);
        } else if (existing.getStatus() == RishtaRequestStatus.PENDING) {
            existing.setStatus(RishtaRequestStatus.ACCEPTED);
            existing.setAcceptedAt(now);
            existing.setChatEnabled(chatEntitled);
            existing = rishtaRequestRepository.saveAndFlush(existing);
        }

        proposal.setRishtaRequest(existing);
        proposalRepository.save(proposal);

        if (chatEntitled && existing.getStatus() == RishtaRequestStatus.ACCEPTED) {
            familyChatService.createRoomForAcceptedRishta(existing);
            subscriptionService.incrementChatRoomUsage(senderUser.getId());
        }
    }

    private boolean hasChatFeature(UUID userId) {
        try {
            subscriptionService.validateFeatureAccess(userId, SubscriptionFeature.CHAT_ROOM);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private List<CustomerProposalItemResponse> collectUserItems(
            UUID userId,
            boolean sentView,
            RishtaRequestStatus statusFilter
    ) {
        List<RishtaRequest> rishtas = sentView
                ? rishtaRequestRepository.findSentWithDetailsAndOptionalStatus(userId, statusFilter)
                : rishtaRequestRepository.findReceivedWithDetailsAndOptionalStatus(userId, statusFilter);

        List<UUID> rishtaIds = rishtas.stream().map(RishtaRequest::getId).toList();
        Map<UUID, Proposal> linkedProposalsByRishta = rishtaIds.isEmpty()
                ? Map.of()
                : proposalRepository.findByRishtaRequestIdIn(rishtaIds).stream()
                .filter(p -> p.getRishtaRequest() != null)
                .collect(Collectors.toMap(
                        p -> p.getRishtaRequest().getId(),
                        Function.identity(),
                        (a, b) -> a
                ));

        List<CustomerProposalItemResponse> items = new ArrayList<>();
        for (RishtaRequest rr : rishtas) {
            CustomerProposalItemResponse mapped = toItemFromRishta(rr, linkedProposalsByRishta.get(rr.getId()), sentView);
            if (statusFilter == null || mapped.getStatus() == statusFilter) {
                items.add(mapped);
            }
        }

        List<Proposal> unlinkedProposals = proposalRepository.findAllForUserWithDetails(userId).stream()
                .filter(p -> p.getRishtaRequest() == null)
                .filter(p -> sentView
                        ? p.getFromProfile().getUserAccount().getId().equals(userId)
                        : p.getToProfile().getUserAccount().getId().equals(userId))
                .toList();

        for (Proposal p : unlinkedProposals) {
            CustomerProposalItemResponse mapped = toItemFromProposal(p, sentView);
            if (statusFilter == null || mapped.getStatus() == statusFilter) {
                items.add(mapped);
            }
        }

        items.sort(Comparator.comparing(
                CustomerProposalItemResponse::getCreatedAt,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));
        return items;
    }

    private CustomerProposalPageResponse toPageResponse(
            List<CustomerProposalItemResponse> all,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);

        int fromIndex = Math.min(safePage * safeSize, all.size());
        int toIndex = Math.min(fromIndex + safeSize, all.size());

        List<CustomerProposalItemResponse> items = all.subList(fromIndex, toIndex);

        int totalPages = all.isEmpty()
                ? 0
                : (int) Math.ceil((double) all.size() / safeSize);

        return CustomerProposalPageResponse.builder()
                .items(items)
                .page(safePage)
                .size(safeSize)
                .totalElements(all.size())
                .totalPages(totalPages)
                .last(safePage + 1 >= totalPages)
                .build();
    }

    private CustomerProposalItemResponse toItemFromRishta(
            RishtaRequest request,
            Proposal linkedProposal,
            boolean sentView
    ) {
        UserAccount otherUser = sentView
                ? request.getReceiverUser()
                : request.getSenderUser();

        UserProfile otherProfile = sentView
                ? request.getReceiverProfile()
                : request.getSenderProfile();

        ParentProfile parent = otherUser != null
                ? parentProfileRepository.findByUserAccountId(otherUser.getId()).orElse(null)
                : null;

        UUID chatRoomId = familyChatRoomRepository
                .findByRishtaRequestId(request.getId())
                .map(FamilyChatRoom::getId)
                .orElse(null);

        RishtaRequestStatus effectiveStatus = linkedProposal != null
                ? mapProposalToCustomerStatus(linkedProposal.getStatus())
                : request.getStatus();

        String relationshipStatus = linkedProposal != null
                ? linkedProposal.getStatus().name()
                : request.getStatus().name();

        boolean pending = effectiveStatus == RishtaRequestStatus.PENDING;

        UserProfile myProfile = sentView
                ? request.getSenderProfile()
                : request.getReceiverProfile();

        boolean blocked = userSafetyService != null
                && request.getSenderUser() != null && request.getReceiverUser() != null
                && userSafetyService.isBlockedBetween(request.getSenderUser().getId(), request.getReceiverUser().getId());
        boolean consentWithdrawn = isPairConsentWithdrawn(myProfile, otherProfile);
        boolean canExposeContact = effectiveStatus == RishtaRequestStatus.ACCEPTED && !blocked && !consentWithdrawn;

        MatchInterestPair pair = resolvePairSnapshot(myProfile, otherProfile);
        String myConsentStatus = resolveMyConsentStatus(myProfile, otherProfile);
        RelationshipMilestoneState milestoneState = resolveMilestoneState(linkedProposal);
        RelationshipFamilySide viewerSide = resolveViewerSide(linkedProposal, myProfile);
        RelationshipStageResolver.ResolvedStage resolvedStage = resolveCustomerStage(
                linkedProposal, milestoneState, consentWithdrawn, blocked, viewerSide
        );

        boolean paused = (linkedProposal != null && linkedProposal.isPaused()) || request.isPaused();

        return CustomerProposalItemResponse.builder()
                .requestId(request.getId())
                .proposalId(linkedProposal != null ? linkedProposal.getId() : null)
                .proposalBusinessId(linkedProposal != null ? linkedProposal.getBusinessId() : null)
                .rishtaRequestId(request.getId())
                .rishtaRequestBusinessId(request.getBusinessId())
                .sourceChannel(linkedProposal != null && linkedProposal.getSourceType() != null
                        && linkedProposal.getSourceType() != com.shadiwaley.server.proposal.domain.ProposalSourceType.CUSTOMER_RISHTA
                        ? "CRM_ASSISTED"
                        : "SELF_SERVICE")
                .otherUserId(otherUser != null ? otherUser.getId() : null)
                .otherProfileId(otherProfile != null ? otherProfile.getId() : null)
                .otherProfileDisplayId(otherProfile != null ? otherProfile.getDisplayId() : null)
                .candidateName(otherProfile != null ? otherProfile.getCandidateFirstName() : null)
                .parentName(parent != null ? parent.getParentName() : null)
                .phone(canExposeContact && otherUser != null ? otherUser.getPhone() : null)
                .side(otherUser != null && otherUser.getSide() != null ? otherUser.getSide().name() : null)
                .age(otherProfile != null ? otherProfile.getCandidateAge() : null)
                .district(parent != null ? parent.getDistrict() : null)
                .state(parent != null ? parent.getState() : null)
                .caste(parent != null ? parent.getCaste() : null)
                .maslak(parent != null ? parent.getMaslak() : null)
                .education(otherProfile != null ? otherProfile.getEducation() : null)
                .professionTitle(otherProfile != null ? otherProfile.getProfessionTitle() : null)
                .status(effectiveStatus)
                .relationshipStatus(relationshipStatus)
                .relationshipStageLabel(paused ? "On Hold" : toCustomerStageLabel(relationshipStatus))
                .paused(paused)
                .holdNotice(paused ? "This relationship is currently on hold." : null)
                .senderNote(request.getSenderNote())
                .chatEnabled(request.isChatEnabled() && !blocked && !consentWithdrawn && !paused)
                .chatRoomId(chatRoomId)
                .expiresAt(request.getExpiresAt())
                .createdAt(request.getCreatedAt())
                .updatedAt(linkedProposal != null && linkedProposal.getUpdatedAt() != null
                        ? linkedProposal.getUpdatedAt()
                        : request.getUpdatedAt())
                .canAccept(!paused && !sentView && pending && !blocked && !consentWithdrawn)
                .canReject(!paused && !sentView && pending && !blocked)
                .canCancel(!paused && sentView && pending)
                .mutualState(pair != null && pair.getMutualState() != null ? pair.getMutualState().name() : null)
                .mutualStateLabel(pair != null && pair.getMutualState() != null ? MutualInterestService.toCustomerLabel(pair.getMutualState()) : null)
                .myConsentStatus(myConsentStatus)
                .consentWithdrawn(consentWithdrawn)
                .blocked(blocked)
                .overallStage(resolvedStage != null && resolvedStage.getOverallStage() != null ? resolvedStage.getOverallStage().name() : null)
                .overallStageLabel(paused ? "On Hold" : (resolvedStage != null ? resolvedStage.getCustomerLabel() : null))
                .meetingState(milestoneState != null ? milestoneState.getMeetingState() : null)
                .engagementState(milestoneState != null && milestoneState.getEngagementState() != null ? milestoneState.getEngagementState().name() : null)
                .engagementDate(milestoneState != null
                        ? (milestoneState.getEngagementFixedDate() != null ? milestoneState.getEngagementFixedDate() : milestoneState.getEngagementProposedDate())
                        : null)
                .nextMilestoneAction(resolvedStage != null ? resolvedStage.getNextRequiredAction() : null)
                .nextRequiredFamilySide(resolvedStage != null ? mapCustomerNextSide(resolvedStage.getNextRequiredFamilySide(), viewerSide) : null)
                .nikahState(milestoneState != null && milestoneState.getNikahState() != null ? milestoneState.getNikahState().name() : null)
                .nikahDate(milestoneState != null
                        ? (milestoneState.getNikahFixedDate() != null ? milestoneState.getNikahFixedDate() : milestoneState.getNikahProposedDate())
                        : null)
                .nikahVerificationStatus(milestoneState != null && milestoneState.getNikahVerificationStatus() != null
                        ? milestoneState.getNikahVerificationStatus().name() : null)
                .relationshipOutcome(milestoneState != null && milestoneState.getRelationshipOutcome() != null
                        ? milestoneState.getRelationshipOutcome().name() : null)
                .outcomeBusinessId(milestoneState != null ? milestoneState.getOutcomeBusinessId() : null)
                .build();
    }

    private CustomerProposalItemResponse toItemFromProposal(
            Proposal proposal,
            boolean sentView
    ) {
        UserProfile otherProfile = sentView ? proposal.getToProfile() : proposal.getFromProfile();
        UserAccount otherUser = otherProfile != null ? otherProfile.getUserAccount() : null;

        ParentProfile parent = otherUser != null
                ? parentProfileRepository.findByUserAccountId(otherUser.getId()).orElse(null)
                : null;

        RishtaRequestStatus mappedStatus = mapProposalToCustomerStatus(proposal.getStatus());
        String relationshipStatus = proposal.getStatus().name();
        boolean pending = mappedStatus == RishtaRequestStatus.PENDING;

        UUID chatRoomId = familyChatRoomRepository.findByProposalId(proposal.getId())
                .map(FamilyChatRoom::getId)
                .orElse(null);

        UserProfile myProfile = sentView ? proposal.getFromProfile() : proposal.getToProfile();

        boolean blocked = userSafetyService != null
                && proposal.getFromProfile().getUserAccount() != null
                && proposal.getToProfile().getUserAccount() != null
                && userSafetyService.isBlockedBetween(
                proposal.getFromProfile().getUserAccount().getId(),
                proposal.getToProfile().getUserAccount().getId()
        );
        boolean consentWithdrawn = isPairConsentWithdrawn(myProfile, otherProfile);
        boolean canExposeContact = mappedStatus == RishtaRequestStatus.ACCEPTED && !blocked && !consentWithdrawn;

        MatchInterestPair pair = resolvePairSnapshot(myProfile, otherProfile);
        String myConsentStatus = resolveMyConsentStatus(myProfile, otherProfile);
        RelationshipMilestoneState milestoneState = resolveMilestoneState(proposal);
        RelationshipFamilySide viewerSide = sentView ? RelationshipFamilySide.FROM_FAMILY : RelationshipFamilySide.TO_FAMILY;
        RelationshipStageResolver.ResolvedStage resolvedStage = resolveCustomerStage(
                proposal, milestoneState, consentWithdrawn, blocked, viewerSide
        );

        boolean paused = proposal.isPaused();

        // Customer-safe view: zero CRM notes, zero assigned employee contact info, zero partner confirmation leaks
        return CustomerProposalItemResponse.builder()
                .requestId(proposal.getId())
                .proposalId(proposal.getId())
                .proposalBusinessId(proposal.getBusinessId())
                .rishtaRequestId(null)
                .rishtaRequestBusinessId(null)
                .sourceChannel("CRM_ASSISTED")
                .otherUserId(otherUser != null ? otherUser.getId() : null)
                .otherProfileId(otherProfile != null ? otherProfile.getId() : null)
                .otherProfileDisplayId(otherProfile != null ? otherProfile.getDisplayId() : null)
                .candidateName(otherProfile != null ? otherProfile.getCandidateFirstName() : null)
                .parentName(parent != null ? parent.getParentName() : null)
                .phone(canExposeContact && otherUser != null ? otherUser.getPhone() : null)
                .side(otherUser != null && otherUser.getSide() != null ? otherUser.getSide().name() : null)
                .age(otherProfile != null ? otherProfile.getCandidateAge() : null)
                .district(parent != null ? parent.getDistrict() : null)
                .state(parent != null ? parent.getState() : null)
                .caste(parent != null ? parent.getCaste() : null)
                .maslak(parent != null ? parent.getMaslak() : null)
                .education(otherProfile != null ? otherProfile.getEducation() : null)
                .professionTitle(otherProfile != null ? otherProfile.getProfessionTitle() : null)
                .status(mappedStatus)
                .relationshipStatus(relationshipStatus)
                .relationshipStageLabel(paused ? "On Hold" : toCustomerStageLabel(relationshipStatus))
                .paused(paused)
                .holdNotice(paused ? "This relationship is currently on hold." : null)
                .senderNote(null)
                .chatEnabled(chatRoomId != null && mappedStatus == RishtaRequestStatus.ACCEPTED && !blocked && !consentWithdrawn && !paused)
                .chatRoomId(chatRoomId)
                .expiresAt(null)
                .createdAt(proposal.getDispatchedAt() != null ? proposal.getDispatchedAt() : proposal.getCreatedAt())
                .updatedAt(proposal.getLastStatusAt() != null ? proposal.getLastStatusAt() : proposal.getUpdatedAt())
                .canAccept(!paused && !sentView && pending && !blocked && !consentWithdrawn)
                .canReject(!paused && !sentView && pending && !blocked)
                .canCancel(!paused && sentView && pending)
                .mutualState(pair != null && pair.getMutualState() != null ? pair.getMutualState().name() : null)
                .mutualStateLabel(pair != null && pair.getMutualState() != null ? MutualInterestService.toCustomerLabel(pair.getMutualState()) : null)
                .myConsentStatus(myConsentStatus)
                .consentWithdrawn(consentWithdrawn)
                .blocked(blocked)
                .overallStage(resolvedStage != null && resolvedStage.getOverallStage() != null ? resolvedStage.getOverallStage().name() : null)
                .overallStageLabel(paused ? "On Hold" : (resolvedStage != null ? resolvedStage.getCustomerLabel() : null))
                .meetingState(milestoneState != null ? milestoneState.getMeetingState() : null)
                .engagementState(milestoneState != null && milestoneState.getEngagementState() != null ? milestoneState.getEngagementState().name() : null)
                .engagementDate(milestoneState != null
                        ? (milestoneState.getEngagementFixedDate() != null ? milestoneState.getEngagementFixedDate() : milestoneState.getEngagementProposedDate())
                        : null)
                .nextMilestoneAction(resolvedStage != null ? resolvedStage.getNextRequiredAction() : null)
                .nextRequiredFamilySide(resolvedStage != null ? mapCustomerNextSide(resolvedStage.getNextRequiredFamilySide(), viewerSide) : null)
                .nikahState(milestoneState != null && milestoneState.getNikahState() != null ? milestoneState.getNikahState().name() : null)
                .nikahDate(milestoneState != null
                        ? (milestoneState.getNikahFixedDate() != null ? milestoneState.getNikahFixedDate() : milestoneState.getNikahProposedDate())
                        : null)
                .nikahVerificationStatus(milestoneState != null && milestoneState.getNikahVerificationStatus() != null
                        ? milestoneState.getNikahVerificationStatus().name() : null)
                .relationshipOutcome(milestoneState != null && milestoneState.getRelationshipOutcome() != null
                        ? milestoneState.getRelationshipOutcome().name() : null)
                .outcomeBusinessId(milestoneState != null ? milestoneState.getOutcomeBusinessId() : null)
                .build();
    }

    public static RishtaRequestStatus mapProposalToCustomerStatus(ProposalStatus status) {
        if (status == null) {
            return RishtaRequestStatus.PENDING;
        }
        return switch (status) {
            case SENT, VIEWED, INTERESTED, SHORTLISTED, MEETING_DISCUSSION -> RishtaRequestStatus.PENDING;
            case ACCEPTED -> RishtaRequestStatus.ACCEPTED;
            case REJECTED, NOT_INTERESTED -> RishtaRequestStatus.REJECTED;
            case CANCELLED -> RishtaRequestStatus.CANCELLED;
            case EXPIRED -> RishtaRequestStatus.EXPIRED;
        };
    }

    public static String toCustomerStageLabel(String relationshipStatus) {
        if (relationshipStatus == null) return "Pending";
        return switch (relationshipStatus) {
            case "SENT", "PENDING" -> "Proposal Sent";
            case "VIEWED" -> "Viewed";
            case "INTERESTED" -> "Interest Expressed";
            case "SHORTLISTED" -> "Shortlisted";
            case "MEETING_DISCUSSION" -> "Family Discussion";
            case "ACCEPTED" -> "Proposal Accepted";
            case "NOT_INTERESTED" -> "Not Interested";
            case "REJECTED" -> "Declined";
            case "CANCELLED" -> "Withdrawn";
            case "EXPIRED" -> "Expired";
            default -> relationshipStatus;
        };
    }

    private List<CustomerProposalStatusHistoryItem> buildCustomerSafeHistory(
            Proposal proposal,
            RishtaRequest rishtaRequest,
            UUID fromUserId,
            UUID toUserId,
            UUID viewerUserId
    ) {
        if (proposal != null) {
            List<ProposalStatusHistory> histories = proposalStatusHistoryRepository.findByProposalIdOrderByCreatedAtAsc(proposal.getId());
            if (!histories.isEmpty()) {
                return histories.stream()
                        .map(h -> CustomerProposalStatusHistoryItem.builder()
                                .status(h.getStatus().name())
                                .label(toCustomerStageLabel(h.getStatus().name()))
                                .actorRole(resolveCustomerSafeActorRole(h, fromUserId, toUserId, viewerUserId))
                                .createdAt(h.getCreatedAt())
                                .build())
                        .toList();
            }
        }

        if (rishtaRequest != null) {
            List<CustomerProposalStatusHistoryItem> items = new ArrayList<>();
            items.add(CustomerProposalStatusHistoryItem.builder()
                    .status("SENT")
                    .label("Proposal Sent")
                    .actorRole(rishtaRequest.getSenderUser().getId().equals(viewerUserId) ? "Your Family" : "Partner Family")
                    .createdAt(rishtaRequest.getCreatedAt())
                    .build());
            if (rishtaRequest.getStatus() != RishtaRequestStatus.PENDING) {
                items.add(CustomerProposalStatusHistoryItem.builder()
                        .status(rishtaRequest.getStatus().name())
                        .label(toCustomerStageLabel(rishtaRequest.getStatus().name()))
                        .actorRole(rishtaRequest.getStatus() == RishtaRequestStatus.CANCELLED
                                ? (rishtaRequest.getSenderUser().getId().equals(viewerUserId) ? "Your Family" : "Partner Family")
                                : (rishtaRequest.getReceiverUser().getId().equals(viewerUserId) ? "Your Family" : "Partner Family"))
                        .createdAt(rishtaRequest.getUpdatedAt())
                        .build());
            }
            return items;
        }

        return List.of();
    }

    private String resolveCustomerSafeActorRole(
            ProposalStatusHistory history,
            UUID fromUserId,
            UUID toUserId,
            UUID viewerUserId
    ) {
        if (history.getActorType() == LifecycleActorType.CUSTOMER || history.getActorType() == LifecycleActorType.GUARDIAN) {
            if (history.getActorUser() != null) {
                return history.getActorUser().getId().equals(viewerUserId) ? "Your Family" : "Partner Family";
            }
            return "Family";
        }
        if (history.getActorType() == LifecycleActorType.EMPLOYEE) {
            return "Qabiltu Matchmaking Advisor";
        }
        return "System";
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

    private List<AuthorizedPhotoResponse> resolveAuthorizedPhotos(UUID viewerUserId, CustomerProposalItemResponse item) {
        if (mediaService == null || item == null || item.getOtherProfileId() == null) {
            return List.of();
        }
        return mediaService.getAuthorizedCandidatePhotos(viewerUserId, item.getOtherProfileId());
    }

    private String resolveCustomerDetailMessage(CustomerProposalItemResponse item) {
        if (item.isBlocked()) {
            return "Relationship is restricted due to a safety block.";
        }
        if (item.isConsentWithdrawn()) {
            return "Consent has been withdrawn. Contact and private photo disclosure are locked under Parda rules.";
        }
        if (item.getStatus() == RishtaRequestStatus.ACCEPTED) {
            return "Proposal accepted. You may coordinate family conversation in chat.";
        }
        return "Respond to this proposal to unlock family conversation.";
    }

    private boolean isPairConsentWithdrawn(UserProfile myProfile, UserProfile otherProfile) {
        if (familyConsentService == null || myProfile == null || otherProfile == null) {
            return false;
        }
        return familyConsentService.isConsentWithdrawnForProfile(myProfile)
                || familyConsentService.isConsentWithdrawnForProfile(otherProfile)
                || familyConsentService.isConsentWithdrawnBetween(myProfile.getId(), otherProfile.getId());
    }

    private MatchInterestPair resolvePairSnapshot(UserProfile myProfile, UserProfile otherProfile) {
        if (mutualInterestService == null || myProfile == null || otherProfile == null) {
            return null;
        }
        String key = CanonicalPairKey.pairKey(myProfile.getId(), otherProfile.getId());
        return mutualInterestService.findPairsByKeys(List.of(key)).get(key);
    }

    private String resolveMyConsentStatus(UserProfile myProfile, UserProfile otherProfile) {
        if (familyConsentService == null || myProfile == null || otherProfile == null) {
            return null;
        }
        if (familyConsentService.isConsentWithdrawnBetween(myProfile.getId(), otherProfile.getId())
                || familyConsentService.isConsentWithdrawnForProfile(myProfile)) {
            return "WITHDRAWN";
        }
        return familyConsentService.hasActiveAuthorizationForPair(myProfile, otherProfile.getId())
                ? "ACTIVE"
                : "PENDING";
    }

    private RelationshipMilestoneState resolveMilestoneState(Proposal proposal) {
        if (relationshipMilestoneService == null || proposal == null) {
            return null;
        }
        return relationshipMilestoneService.getStateMapByProposalIds(List.of(proposal.getId())).get(proposal.getId());
    }

    private RelationshipFamilySide resolveViewerSide(Proposal proposal, UserProfile myProfile) {
        if (proposal == null || myProfile == null || proposal.getFromProfile() == null) {
            return null;
        }
        return Objects.equals(proposal.getFromProfile().getId(), myProfile.getId())
                ? RelationshipFamilySide.FROM_FAMILY
                : RelationshipFamilySide.TO_FAMILY;
    }

    private RelationshipStageResolver.ResolvedStage resolveCustomerStage(
            Proposal proposal,
            RelationshipMilestoneState state,
            boolean consentWithdrawn,
            boolean blocked,
            RelationshipFamilySide viewerSide
    ) {
        if (relationshipMilestoneService == null || proposal == null) {
            return null;
        }
        return relationshipMilestoneService.resolveSummaryStage(proposal, state, consentWithdrawn, blocked, viewerSide);
    }

    private String mapCustomerNextSide(String rawSide, RelationshipFamilySide viewerSide) {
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
}