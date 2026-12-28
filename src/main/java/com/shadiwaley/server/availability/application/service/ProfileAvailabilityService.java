package com.shadiwaley.server.availability.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.availability.domain.ProfileAvailabilityLockState;
import com.shadiwaley.server.availability.dto.request.ConfirmationLockBackfillRequest;
import com.shadiwaley.server.availability.dto.response.ConfirmationLockBackfillResponse;
import com.shadiwaley.server.availability.infrastructure.entity.ProfileAvailabilityLock;
import com.shadiwaley.server.availability.infrastructure.entity.ProfileUnavailableStatusView;
import com.shadiwaley.server.availability.infrastructure.repository.ProfileAvailabilityLockRepository;
import com.shadiwaley.server.availability.infrastructure.repository.ProfileUnavailableStatusRepository;
import com.shadiwaley.server.chat.infrastructure.entity.FamilyChatRoom;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.crm.domain.CrmTimelineEventType;
import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.milestone.domain.RelationshipOutcome;
import com.shadiwaley.server.milestone.infrastructure.entity.RelationshipMilestoneState;
import com.shadiwaley.server.milestone.infrastructure.repository.RelationshipMilestoneStateRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.application.service.ProposalLifecycleService;
import com.shadiwaley.server.proposal.application.service.ProposalTimelineService;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.proposal.domain.ProposalTransitionPolicy;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.proposal.infrastructure.repository.ProposalRepository;
import com.shadiwaley.server.rishta.domain.RishtaRequestStatus;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.rishta.infrastructure.repository.RishtaRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Authoritative availability & confirmation-lock service.
 * Ensures both profiles in an ACCEPTED rishta are locked atomically and excluded
 * from all matchmaking, WhatsApp dispatch, and browse paths until released or made permanent.
 */
@Service
@RequiredArgsConstructor
public class ProfileAvailabilityService {

    public enum OutcomeLockAction {
        RELEASE,
        MAKE_PERMANENT
    }

    private final ProfileAvailabilityLockRepository lockRepository;
    private final UserProfileRepository userProfileRepository;
    private final ProposalRepository proposalRepository;
    private final RelationshipMilestoneStateRepository milestoneStateRepository;
    private final ProposalTimelineService proposalTimelineService;
    private final AuditLogService auditLogService;
    private final ProposalTransitionPolicy transitionPolicy;

    private RishtaRequestRepository rishtaRequestRepository;
    private ProposalLifecycleService proposalLifecycleService;
    private ProfileUnavailableStatusRepository unavailableStatusRepository;

    @Autowired(required = false)
    public void setRishtaRequestRepository(RishtaRequestRepository rishtaRequestRepository) {
        this.rishtaRequestRepository = rishtaRequestRepository;
    }

    @Autowired(required = false)
    public void setProposalLifecycleService(@Lazy ProposalLifecycleService proposalLifecycleService) {
        this.proposalLifecycleService = proposalLifecycleService;
    }

    @Autowired(required = false)
    public void setUnavailableStatusRepository(ProfileUnavailableStatusRepository unavailableStatusRepository) {
        this.unavailableStatusRepository = unavailableStatusRepository;
    }

    @Transactional(readOnly = true)
    public boolean isProfileAvailable(UUID profileId) {
        if (profileId == null) {
            return false;
        }
        if (unavailableStatusRepository != null) {
            return !unavailableStatusRepository.existsByProfileId(profileId);
        }
        return !lockRepository.existsActiveOrPermanentLock(profileId);
    }

    @Transactional(readOnly = true)
    public Set<UUID> findUnavailableProfileIds(Collection<UUID> profileIds) {
        if (profileIds == null || profileIds.isEmpty()) {
            return Set.of();
        }
        if (unavailableStatusRepository != null) {
            return unavailableStatusRepository.findByProfileIdIn(profileIds).stream()
                    .map(ProfileUnavailableStatusView::getProfileId)
                    .collect(Collectors.toSet());
        }
        return lockRepository.findActiveOrPermanentByProfileIds(profileIds).stream()
                .map(lock -> lock.getProfile().getId())
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public void assertProfilesAvailableForMatchmaking(UUID profileAId, UUID profileBId, boolean customerFacing) {
        assertProfilesAvailableExcluding(profileAId, profileBId, null, null, customerFacing, "matchmaking");
    }

    @Transactional(readOnly = true)
    public void assertProfilesAvailableForProposalTransition(
            Proposal proposal,
            boolean customerFacing,
            String targetStageLabel
    ) {
        if (proposal == null || proposal.getFromProfile() == null || proposal.getToProfile() == null) {
            return;
        }
        UUID excludeProposalId = proposal.getId();
        UUID excludeRishtaId = proposal.getRishtaRequest() != null ? proposal.getRishtaRequest().getId() : null;
        assertProfilesAvailableExcluding(
                proposal.getFromProfile().getId(),
                proposal.getToProfile().getId(),
                excludeProposalId,
                excludeRishtaId,
                customerFacing,
                targetStageLabel != null ? targetStageLabel : "this stage"
        );
    }

    private void assertProfilesAvailableExcluding(
            UUID profileAId,
            UUID profileBId,
            UUID excludeProposalId,
            UUID excludeRishtaRequestId,
            boolean customerFacing,
            String actionContext
    ) {
        if (profileAId == null || profileBId == null) {
            return;
        }
        List<UUID> pairIds = profileAId.equals(profileBId) ? List.of(profileAId) : List.of(profileAId, profileBId);
        if (unavailableStatusRepository != null) {
            List<ProfileUnavailableStatusView> conflicts = unavailableStatusRepository.findByProfileIdIn(pairIds).stream()
                    .filter(entry -> excludeProposalId == null || entry.getProposalId() == null || !entry.getProposalId().equals(excludeProposalId))
                    .filter(entry -> excludeRishtaRequestId == null || entry.getRishtaRequestId() == null || !entry.getRishtaRequestId().equals(excludeRishtaRequestId))
                    .toList();
            if (conflicts.isEmpty()) {
                return;
            }
            if (customerFacing) {
                // Never reveal why or with whom the other family is unavailable.
                throw new LifecycleConflictException(
                        "PROFILE_UNAVAILABLE",
                        "This profile is currently not available for matchmaking."
                );
            }
            ProfileUnavailableStatusView first = conflicts.get(0);
            String profileCode = userProfileRepository.findById(first.getProfileId())
                    .map(UserProfile::getDisplayId)
                    .orElse(String.valueOf(first.getProfileId()));
            String conflictRef = resolveConflictRef(first);
            String prefix = "matchmaking".equals(actionContext)
                    ? "Profile " + profileCode + " is unavailable"
                    : "Cannot move rishta to " + actionContext + ": profile " + profileCode + " is unavailable";
            throw new LifecycleConflictException(
                    "PROFILE_UNAVAILABLE",
                    prefix + " because of an existing fixed/confirmed rishta"
                            + (conflictRef != null ? " (" + conflictRef + ")" : "") + "."
            );
        }

        List<ProfileAvailabilityLock> locks = lockRepository.findActiveOrPermanentByProfileIds(pairIds).stream()
                .filter(lock -> excludeProposalId == null || lock.getProposal() == null || !lock.getProposal().getId().equals(excludeProposalId))
                .toList();
        if (locks.isEmpty()) {
            return;
        }
        if (customerFacing) {
            throw new LifecycleConflictException(
                    "PROFILE_UNAVAILABLE",
                    "This profile is currently not available for matchmaking."
            );
        }
        ProfileAvailabilityLock first = locks.get(0);
        String profileCode = first.getProfile() != null ? first.getProfile().getDisplayId() : String.valueOf(profileBId);
        throw new LifecycleConflictException(
                "PROFILE_UNAVAILABLE",
                "Profile " + profileCode + " is currently locked in a confirmed rishta and unavailable for " + actionContext + "."
        );
    }

    private String resolveConflictRef(ProfileUnavailableStatusView entry) {
        if (entry == null) {
            return null;
        }
        if (entry.getProposalId() != null) {
            return proposalRepository.findById(entry.getProposalId())
                    .map(this::ref)
                    .orElse(String.valueOf(entry.getProposalId()));
        }
        if (entry.getRishtaRequestId() != null && rishtaRequestRepository != null) {
            return rishtaRequestRepository.findById(entry.getRishtaRequestId())
                    .map(rr -> rr.getBusinessId() != null ? rr.getBusinessId() : String.valueOf(rr.getId()))
                    .orElse(String.valueOf(entry.getRishtaRequestId()));
        }
        return null;
    }

    /**
     * Acquires pessimistic write locks on both profiles in deterministic UUID order, validates
     * no active/permanent confirmation lock exists for another proposal (unless SUPER_ADMIN
     * overrides an ACTIVE lock with a mandatory reason), persists ACTIVE locks for both profiles,
     * and pauses all other unpaused ACTIVE-phase proposals involving either profile.
     */
    @Transactional
    public void lockPairAndPauseOthersOnAccepted(
            Proposal acceptedProposal,
            LifecycleActorType actorType,
            EmployeeAccount actorEmployee,
            String actorName,
            boolean superAdminOverrideLock,
            String lockOverrideReason
    ) {
        if (acceptedProposal == null || acceptedProposal.getFromProfile() == null || acceptedProposal.getToProfile() == null) {
            throw new IllegalArgumentException("Proposal and both profiles must exist");
        }
        UUID fromId = acceptedProposal.getFromProfile().getId();
        UUID toId = acceptedProposal.getToProfile().getId();

        // Deterministic lock order prevents deadlocks under concurrent double-accept races.
        List<UUID> orderedIds = fromId.compareTo(toId) <= 0 ? List.of(fromId, toId) : List.of(toId, fromId);
        UserProfile firstLocked = userProfileRepository.findByIdForUpdate(orderedIds.get(0)).orElse(acceptedProposal.getFromProfile());
        UserProfile secondLocked = orderedIds.get(0).equals(orderedIds.get(1))
                ? firstLocked
                : userProfileRepository.findByIdForUpdate(orderedIds.get(1)).orElse(acceptedProposal.getToProfile());

        List<ProfileAvailabilityLock> existingLocks = lockRepository.findActiveOrPermanentByProfileIds(List.of(fromId, toId));
        Set<UUID> alreadyLockedByThisProposal = new HashSet<>();
        Map<UUID, Proposal> supersededProposals = new LinkedHashMap<>();
        Instant now = Instant.now();

        for (ProfileAvailabilityLock existing : existingLocks) {
            if (existing.getProposal() != null && existing.getProposal().getId().equals(acceptedProposal.getId())) {
                alreadyLockedByThisProposal.add(existing.getProfile().getId());
                continue;
            }
            if (existing.getState() == ProfileAvailabilityLockState.PERMANENT) {
                throw new LifecycleConflictException(
                        "PROFILE_PERMANENTLY_LOCKED",
                        "Cannot confirm rishta: one of the profiles is permanently locked following a completed Nikah marriage."
                );
            }
            if (!superAdminOverrideLock) {
                String profileRef = existing.getProfile() != null ? existing.getProfile().getDisplayId() : "Profile";
                String conflictRef = existing.getProposal() != null && existing.getProposal().getBusinessId() != null
                        ? existing.getProposal().getBusinessId()
                        : String.valueOf(existing.getProposal() != null ? existing.getProposal().getId() : "");
                throw new LifecycleConflictException(
                        "PROFILE_LOCKED_BY_CONFIRMED_RISHTA",
                        profileRef + " is already in a confirmed rishta (" + conflictRef + "). SUPER_ADMIN override with a mandatory reason is required."
                );
            }
            if (actorType != LifecycleActorType.EMPLOYEE || actorEmployee == null || actorEmployee.getRole() != EmployeeRole.SUPER_ADMIN) {
                throw new AccessDeniedException("Only SUPER_ADMIN may override an existing confirmation lock.");
            }
            if (lockOverrideReason == null || lockOverrideReason.isBlank()) {
                throw new IllegalArgumentException("A mandatory override reason is required when overriding a confirmation lock.");
            }

            if (existing.getProposal() != null) {
                supersededProposals.put(existing.getProposal().getId(), existing.getProposal());
            } else {
                existing.setState(ProfileAvailabilityLockState.RELEASED);
                existing.setReleasedAt(now);
                existing.setReleasedByActorType(LifecycleActorType.EMPLOYEE);
                existing.setReleasedByEmployee(actorEmployee);
                existing.setOverrideReason("Overridden for " + ref(acceptedProposal) + ": " + lockOverrideReason.trim());
                lockRepository.saveAndFlush(existing);
            }
        }

        // Also enforce rule (b): unclosed ACCEPTED proposals/rishta requests that have no lock row yet.
        if (unavailableStatusRepository != null) {
            UUID linkedRequestId = acceptedProposal.getRishtaRequest() != null ? acceptedProposal.getRishtaRequest().getId() : null;
            List<ProfileUnavailableStatusView> ruleBConflicts = unavailableStatusRepository.findByProfileIdIn(List.of(fromId, toId)).stream()
                    .filter(entry -> entry.getProposalId() == null || !entry.getProposalId().equals(acceptedProposal.getId()))
                    .filter(entry -> linkedRequestId == null || entry.getRishtaRequestId() == null || !entry.getRishtaRequestId().equals(linkedRequestId))
                    .filter(entry -> !"ACTIVE".equals(entry.getSourceKind()) && !"PERMANENT".equals(entry.getSourceKind()))
                    .toList();
            for (ProfileUnavailableStatusView entry : ruleBConflicts) {
                if ("MARRIED_PROPOSAL".equals(entry.getSourceKind())) {
                    throw new LifecycleConflictException(
                            "PROFILE_PERMANENTLY_LOCKED",
                            "Cannot confirm rishta: one of the profiles is already closed in a completed marriage."
                    );
                }
                if (!superAdminOverrideLock) {
                    String profileRef = userProfileRepository.findById(entry.getProfileId())
                            .map(UserProfile::getDisplayId)
                            .orElse("Profile");
                    String conflictRef = resolveConflictRef(entry);
                    throw new LifecycleConflictException(
                            "PROFILE_LOCKED_BY_CONFIRMED_RISHTA",
                            profileRef + " is already in a confirmed rishta (" + (conflictRef != null ? conflictRef : "unlinked")
                                    + "). SUPER_ADMIN override with a mandatory reason is required."
                    );
                }
                if (actorType != LifecycleActorType.EMPLOYEE || actorEmployee == null || actorEmployee.getRole() != EmployeeRole.SUPER_ADMIN) {
                    throw new AccessDeniedException("Only SUPER_ADMIN may override an existing confirmation lock.");
                }
                if (lockOverrideReason == null || lockOverrideReason.isBlank()) {
                    throw new IllegalArgumentException("A mandatory override reason is required when overriding a confirmation lock.");
                }
                if (entry.getProposalId() != null && !supersededProposals.containsKey(entry.getProposalId())) {
                    proposalRepository.findById(entry.getProposalId())
                            .ifPresent(p -> supersededProposals.put(p.getId(), p));
                }
            }
        }

        if (!supersededProposals.isEmpty()) {
            String trimmedOverride = lockOverrideReason.trim();
            for (Proposal oldProposal : supersededProposals.values()) {
                List<ProfileAvailabilityLock> allOldLocks = new ArrayList<>(
                        lockRepository.findByProposalIdAndState(oldProposal.getId(), ProfileAvailabilityLockState.ACTIVE)
                );
                if (allOldLocks.isEmpty()) {
                    for (ProfileAvailabilityLock conflicting : existingLocks) {
                        if (conflicting.getProposal() != null
                                && conflicting.getProposal().getId().equals(oldProposal.getId())
                                && conflicting.getState() == ProfileAvailabilityLockState.ACTIVE) {
                            allOldLocks.add(conflicting);
                        }
                    }
                }
                List<String> affectedProfiles = new ArrayList<>();
                for (ProfileAvailabilityLock oldLock : allOldLocks) {
                    oldLock.setState(ProfileAvailabilityLockState.RELEASED);
                    oldLock.setReleasedAt(now);
                    oldLock.setReleasedByActorType(LifecycleActorType.EMPLOYEE);
                    oldLock.setReleasedByEmployee(actorEmployee);
                    oldLock.setOverrideReason("Overridden for " + ref(acceptedProposal) + ": " + trimmedOverride);
                    lockRepository.saveAndFlush(oldLock);
                    if (oldLock.getProfile() != null) {
                        affectedProfiles.add(oldLock.getProfile().getDisplayId() != null
                                ? oldLock.getProfile().getDisplayId()
                                : String.valueOf(oldLock.getProfile().getId()));
                        auditLogService.record(
                                AuditAction.PROFILE_AVAILABILITY_LOCK_RELEASED,
                                AuditEntityType.USER_PROFILE,
                                oldLock.getProfile().getId(),
                                "Lock released by SUPER_ADMIN override when confirming " + ref(acceptedProposal)
                                        + " (superseded " + ref(oldProposal) + "). Reason: " + trimmedOverride
                        );
                    }
                }

                String overrideNote = "Superseded by SUPER_ADMIN confirmation lock override for "
                        + ref(acceptedProposal) + ". Reason: " + trimmedOverride;
                if (proposalLifecycleService != null) {
                    proposalLifecycleService.applyTransition(
                            oldProposal,
                            ProposalLifecycleService.TransitionCommand.builder()
                                    .proposalId(oldProposal.getId())
                                    .targetStatus(ProposalStatus.CANCELLED)
                                    .note(overrideNote)
                                    .actorType(LifecycleActorType.EMPLOYEE)
                                    .actorEmployee(actorEmployee)
                                    .actorDisplayName(actorName)
                                    .pipelineContext(true)
                                    .syncLinkedRishtaRequest(true)
                                    .build()
                    );
                } else {
                    oldProposal.setStatus(ProposalStatus.CANCELLED);
                    oldProposal.setClosedReason(overrideNote);
                    oldProposal.setLastStatusAt(now);
                    oldProposal.setLastUpdatedAt(now);
                    oldProposal.setLastUpdatedByActorType(LifecycleActorType.EMPLOYEE);
                    oldProposal.setLastUpdatedByEmployee(actorEmployee);
                    oldProposal.setLastUpdatedByName(actorName);
                    proposalRepository.saveAndFlush(oldProposal);
                }

                String profileListText = affectedProfiles.isEmpty() ? "profile" : String.join(", ", affectedProfiles);
                auditLogService.record(
                        AuditAction.PROFILE_CONFIRMATION_LOCK_OVERRIDDEN,
                        AuditEntityType.PROPOSAL,
                        acceptedProposal.getId(),
                        "SUPER_ADMIN overrode confirmation lock on [" + profileListText
                                + "] and superseded " + ref(oldProposal) + ". Reason: " + trimmedOverride
                );
                auditLogService.record(
                        AuditAction.PROFILE_CONFIRMATION_LOCK_OVERRIDDEN,
                        AuditEntityType.PROPOSAL,
                        oldProposal.getId(),
                        "Proposal " + ref(oldProposal) + " superseded/cancelled by SUPER_ADMIN lock override for "
                                + ref(acceptedProposal) + " (unlocked: " + profileListText + "). Reason: " + trimmedOverride
                );
            }
        }

        List<UserProfile> toLock = fromId.equals(toId)
                ? List.of(firstLocked)
                : List.of(firstLocked, secondLocked);

        for (UserProfile profile : toLock) {
            if (alreadyLockedByThisProposal.contains(profile.getId())) {
                continue;
            }
            ProfileAvailabilityLock lock = new ProfileAvailabilityLock();
            lock.setProfile(profile);
            lock.setProposal(acceptedProposal);
            lock.setState(ProfileAvailabilityLockState.ACTIVE);
            lock.setReason("Confirmed rishta " + ref(acceptedProposal));
            lock.setLockedAt(now);
            lock.setOverrideReason(superAdminOverrideLock && lockOverrideReason != null ? lockOverrideReason.trim() : null);
            lock.setCreatedByActorType(actorType != null ? actorType : LifecycleActorType.SYSTEM);
            lock.setCreatedByEmployee(actorType == LifecycleActorType.EMPLOYEE ? actorEmployee : null);
            lockRepository.saveAndFlush(lock);

            auditLogService.record(
                    AuditAction.PROFILE_AVAILABILITY_LOCKED,
                    AuditEntityType.USER_PROFILE,
                    profile.getId(),
                    "Profile locked for confirmed rishta " + ref(acceptedProposal)
            );
        }

        pauseOtherActiveProposals(acceptedProposal, List.of(fromId, toId), now);
    }

    private void pauseOtherActiveProposals(Proposal acceptedProposal, List<UUID> profileIds, Instant now) {
        List<Proposal> others = proposalRepository.findUnpausedActiveProposalsForProfiles(
                acceptedProposal.getId(),
                profileIds
        );
        String reason = "Paused automatically: a participant entered confirmed rishta "
                + ref(acceptedProposal) + ". CRM review required.";
        for (Proposal other : others) {
            other.setPaused(true);
            other.setPausedByProposal(acceptedProposal);
            other.setPausedAt(now);
            other.setPausedReason(reason);
            other.setLastUpdatedAt(now);
            other.setUpdatedAt(now);
            proposalRepository.save(other);

            if (other.getCrmCase() != null) {
                proposalTimelineService.addProposalTimeline(
                        other.getCrmCase(),
                        CrmTimelineEventType.PIPELINE_STAGE_CHANGED,
                        "Proposal paused for CRM review",
                        "Proposal " + ref(other) + " was paused automatically after a participant confirmed another rishta.",
                        other
                );
            }

            auditLogService.record(
                    AuditAction.PROPOSAL_PAUSED_BY_CONFIRMATION,
                    AuditEntityType.PROPOSAL,
                    other.getId(),
                    "Proposal " + ref(other) + " paused by confirmation of " + ref(acceptedProposal)
            );
        }

        if (rishtaRequestRepository != null) {
            UUID excludeReqId = acceptedProposal.getRishtaRequest() != null
                    ? acceptedProposal.getRishtaRequest().getId()
                    : null;
            List<RishtaRequest> pendingRequests = rishtaRequestRepository.findUnpausedPendingRequestsForProfiles(
                    excludeReqId,
                    profileIds
            );
            for (RishtaRequest pending : pendingRequests) {
                pending.setPaused(true);
                pending.setPausedByProposal(acceptedProposal);
                pending.setPausedAt(now);
                pending.setPausedReason(reason);
                pending.setUpdatedAt(now);
                rishtaRequestRepository.save(pending);

                auditLogService.record(
                        AuditAction.RISHTA_REQUEST_PAUSED_BY_CONFIRMATION,
                        AuditEntityType.RISHTA_REQUEST,
                        pending.getId(),
                        "Pending rishta request " + (pending.getBusinessId() != null ? pending.getBusinessId() : pending.getId())
                                + " paused by confirmation of " + ref(acceptedProposal)
                );
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean isRoomFrozenByConfirmation(FamilyChatRoom room) {
        if (room == null) {
            return false;
        }
        Proposal linkedProposal = room.getProposal();
        if (linkedProposal != null && linkedProposal.isPaused()) {
            return true;
        }
        RishtaRequest linkedRequest = room.getRishtaRequest();
        if (linkedRequest != null && linkedRequest.isPaused()) {
            return true;
        }
        List<UUID> profileIds = new ArrayList<>(2);
        if (room.getFromProfile() != null && room.getFromProfile().getId() != null) {
            profileIds.add(room.getFromProfile().getId());
        } else if (room.getBoyUser() != null && room.getBoyUser().getId() != null) {
            userProfileRepository.findByUserAccountId(room.getBoyUser().getId()).ifPresent(p -> profileIds.add(p.getId()));
        }
        if (room.getToProfile() != null && room.getToProfile().getId() != null) {
            profileIds.add(room.getToProfile().getId());
        } else if (room.getGirlUser() != null && room.getGirlUser().getId() != null) {
            userProfileRepository.findByUserAccountId(room.getGirlUser().getId()).ifPresent(p -> profileIds.add(p.getId()));
        }
        if (profileIds.isEmpty()) {
            return false;
        }
        UUID linkedProposalId = linkedProposal != null ? linkedProposal.getId() : null;
        UUID linkedRequestId = linkedRequest != null ? linkedRequest.getId() : null;
        if (unavailableStatusRepository != null) {
            return unavailableStatusRepository.findByProfileIdIn(profileIds).stream()
                    .anyMatch(entry ->
                            (entry.getProposalId() == null || !entry.getProposalId().equals(linkedProposalId))
                                    && (entry.getRishtaRequestId() == null || !entry.getRishtaRequestId().equals(linkedRequestId)));
        }
        return lockRepository.findActiveOrPermanentByProfileIds(profileIds).stream()
                .anyMatch(lock -> lock.getProposal() == null || !lock.getProposal().getId().equals(linkedProposalId));
    }

    @Transactional
    public RishtaRequest resumePausedRishtaRequest(RishtaRequest request, EmployeeAccount actor, String note) {
        if (request == null || !request.isPaused() || request.getStatus() != RishtaRequestStatus.PENDING) {
            throw new IllegalStateException("Only paused pending rishta requests can be resumed");
        }
        UUID fromId = request.getSenderProfile().getId();
        UUID toId = request.getReceiverProfile().getId();
        List<UUID> ordered = fromId.compareTo(toId) <= 0 ? List.of(fromId, toId) : List.of(toId, fromId);
        userProfileRepository.findByIdForUpdate(ordered.get(0));
        if (!ordered.get(0).equals(ordered.get(1))) {
            userProfileRepository.findByIdForUpdate(ordered.get(1));
        }

        assertProfilesAvailableForMatchmaking(fromId, toId, false);

        Instant now = Instant.now();
        request.setPaused(false);
        request.setPausedByProposal(null);
        request.setPausedAt(null);
        request.setPausedReason(null);
        request.setUpdatedAt(now);
        RishtaRequest saved = rishtaRequestRepository.saveAndFlush(request);

        auditLogService.record(
                AuditAction.RISHTA_REQUEST_PAUSED_RESUMED,
                AuditEntityType.RISHTA_REQUEST,
                saved.getId(),
                "Paused rishta request " + (saved.getBusinessId() != null ? saved.getBusinessId() : saved.getId())
                        + " resumed by " + (actor != null ? actor.getFullName() : "CRM")
                        + (note != null && !note.isBlank() ? ". Note: " + note.trim() : "")
        );
        return saved;
    }

    @Transactional
    public RishtaRequest cancelPausedRishtaRequest(RishtaRequest request, EmployeeAccount actor, String reason) {
        if (request == null || request.getStatus() != RishtaRequestStatus.PENDING) {
            throw new IllegalStateException("Only pending rishta requests can be cancelled");
        }
        Instant now = Instant.now();
        request.setPaused(false);
        request.setPausedByProposal(null);
        request.setPausedAt(null);
        request.setPausedReason(null);
        request.setStatus(RishtaRequestStatus.CANCELLED);
        request.setCancelledAt(now);
        request.setChatEnabled(false);
        request.setUpdatedAt(now);
        RishtaRequest saved = rishtaRequestRepository.saveAndFlush(request);

        auditLogService.record(
                AuditAction.RISHTA_REQUEST_CANCELLED,
                AuditEntityType.RISHTA_REQUEST,
                saved.getId(),
                "Paused rishta request " + (saved.getBusinessId() != null ? saved.getBusinessId() : saved.getId())
                        + " cancelled by " + (actor != null ? actor.getFullName() : "CRM")
                        + (reason != null && !reason.isBlank() ? ". Reason: " + reason.trim() : "")
        );
        return saved;
    }

    /**
     * Single canonical release / permanentization method called from both
     * ProposalLifecycleService (ACCEPTED -> CANCELLED) and RelationshipMilestoneService
     * (SUCCESSFULLY_COMPLETED / BROKEN_CANCELLED / WITHDRAWN_OR_CLOSED).
     * Does NOT auto-resume paused proposals; paused items remain in PAUSED_REVIEW for CRM action.
     */
    @Transactional
    public void releaseOrFinalizeOnOutcome(
            Proposal proposal,
            OutcomeLockAction action,
            String reason,
            LifecycleActorType actorType,
            EmployeeAccount actorEmployee
    ) {
        if (proposal == null || action == null) {
            return;
        }
        Instant now = Instant.now();
        List<ProfileAvailabilityLock> locks = lockRepository.findActiveOrPermanentByProposalId(proposal.getId());

        if (action == OutcomeLockAction.MAKE_PERMANENT) {
            if (locks.isEmpty() && proposal.getFromProfile() != null && proposal.getToProfile() != null) {
                for (UserProfile p : List.of(proposal.getFromProfile(), proposal.getToProfile())) {
                    if (!lockRepository.existsActiveOrPermanentLock(p.getId())) {
                        ProfileAvailabilityLock lock = new ProfileAvailabilityLock();
                        lock.setProfile(p);
                        lock.setProposal(proposal);
                        lock.setState(ProfileAvailabilityLockState.PERMANENT);
                        lock.setReason(reason != null && !reason.isBlank() ? reason : "Verified Nikah marriage completed (" + ref(proposal) + ")");
                        lock.setLockedAt(now);
                        lock.setCreatedByActorType(actorType != null ? actorType : LifecycleActorType.EMPLOYEE);
                        lock.setCreatedByEmployee(actorEmployee);
                        lockRepository.save(lock);
                        auditLogService.record(
                                AuditAction.PROFILE_AVAILABILITY_PERMANENT,
                                AuditEntityType.USER_PROFILE,
                                p.getId(),
                                "Profile permanently locked after verified Nikah completion on " + ref(proposal)
                        );
                    }
                }
                return;
            }
            for (ProfileAvailabilityLock lock : locks) {
                if (lock.getState() == ProfileAvailabilityLockState.PERMANENT) {
                    continue;
                }
                lock.setState(ProfileAvailabilityLockState.PERMANENT);
                if (reason != null && !reason.isBlank()) {
                    lock.setReason(reason);
                }
                lockRepository.save(lock);
                auditLogService.record(
                        AuditAction.PROFILE_AVAILABILITY_PERMANENT,
                        AuditEntityType.USER_PROFILE,
                        lock.getProfile().getId(),
                        "Profile confirmation lock made PERMANENT for " + ref(proposal)
                );
            }
            return;
        }

        // action == RELEASE (BROKEN_CANCELLED, WITHDRAWN_OR_CLOSED, or ACCEPTED -> CANCELLED before nikah completion)
        for (ProfileAvailabilityLock lock : locks) {
            if (lock.getState() == ProfileAvailabilityLockState.PERMANENT) {
                // Permanent marriage locks must never be auto-released.
                continue;
            }
            lock.setState(ProfileAvailabilityLockState.RELEASED);
            lock.setReleasedAt(now);
            lock.setReleasedByActorType(actorType != null ? actorType : LifecycleActorType.SYSTEM);
            lock.setReleasedByEmployee(actorType == LifecycleActorType.EMPLOYEE ? actorEmployee : null);
            lockRepository.save(lock);

            auditLogService.record(
                    AuditAction.PROFILE_AVAILABILITY_LOCK_RELEASED,
                    AuditEntityType.USER_PROFILE,
                    lock.getProfile().getId(),
                    "Profile confirmation lock released from " + ref(proposal)
                            + (reason != null && !reason.isBlank() ? ". Reason: " + reason : "")
            );
        }
    }

    /**
     * Explicit CRM review action to resume a paused proposal.
     * Fails with conflict if either profile is currently locked in another confirmed rishta.
     */
    @Transactional
    public Proposal resumePausedProposal(Proposal proposal, EmployeeAccount actor, String note) {
        if (!proposal.isPaused()) {
            throw new IllegalStateException("Proposal is not paused");
        }
        if (transitionPolicy.isTerminal(proposal.getStatus()) || proposal.getStatus() == ProposalStatus.ACCEPTED) {
            throw new LifecycleConflictException(
                    "INVALID_RESUME_STATE",
                    "Only paused ACTIVE-phase proposals can be resumed (current status: " + proposal.getStatus() + ")"
            );
        }

        UUID fromId = proposal.getFromProfile().getId();
        UUID toId = proposal.getToProfile().getId();
        List<UUID> ordered = fromId.compareTo(toId) <= 0 ? List.of(fromId, toId) : List.of(toId, fromId);
        userProfileRepository.findByIdForUpdate(ordered.get(0));
        if (!ordered.get(0).equals(ordered.get(1))) {
            userProfileRepository.findByIdForUpdate(ordered.get(1));
        }

        assertProfilesAvailableForMatchmaking(fromId, toId, false);

        Instant now = Instant.now();
        proposal.setPaused(false);
        proposal.setPausedByProposal(null);
        proposal.setPausedAt(null);
        proposal.setPausedReason(null);
        proposal.setLastUpdatedByActorType(LifecycleActorType.EMPLOYEE);
        proposal.setLastUpdatedByEmployee(actor);
        proposal.setLastUpdatedByName(actor != null ? actor.getFullName() : "CRM");
        proposal.setLastUpdatedAt(now);
        proposal.setUpdatedAt(now);

        Proposal saved = proposalRepository.saveAndFlush(proposal);

        if (saved.getCrmCase() != null) {
            proposalTimelineService.addProposalTimeline(
                    saved.getCrmCase(),
                    CrmTimelineEventType.PIPELINE_STAGE_CHANGED,
                    "Paused proposal resumed",
                    "Paused proposal " + ref(saved) + " resumed by CRM review"
                            + (note != null && !note.isBlank() ? ". Note: " + note.trim() : ""),
                    saved
            );
        }

        auditLogService.record(
                AuditAction.PROPOSAL_PAUSED_RESUMED,
                AuditEntityType.PROPOSAL,
                saved.getId(),
                "Paused proposal " + ref(saved) + " resumed by " + (actor != null ? actor.getFullName() : "CRM")
                        + (note != null && !note.isBlank() ? ". Note: " + note.trim() : "")
        );

        return saved;
    }

    @Transactional(readOnly = true)
    public ConfirmationLockBackfillResponse getFixedRishtasWithoutLockReport(EmployeeAccount actor) {
        ConfirmationLockBackfillRequest dryRunReq = new ConfirmationLockBackfillRequest();
        dryRunReq.setDryRun(true);
        dryRunReq.setPauseConflictingActives(false);
        return backfillConfirmationLocks(dryRunReq, actor);
    }

    /**
     * Admin-triggered legacy backfill. Defaults to dryRun=true. Bulk pausing of other active
     * proposals happens only when dryRun=false AND pauseConflictingActives=true.
     */
    @Transactional
    public ConfirmationLockBackfillResponse backfillConfirmationLocks(
            ConfirmationLockBackfillRequest request,
            EmployeeAccount actor
    ) {
        boolean dryRun = request == null || request.isDryRun();
        boolean pauseOthers = request != null && request.isPauseConflictingActives();

        List<Proposal> acceptedProposals = proposalRepository.findAllAcceptedWithProfiles();
        Map<UUID, RelationshipMilestoneState> milestoneByProposal = acceptedProposals.isEmpty()
                ? Map.of()
                : milestoneStateRepository.findByProposalIdIn(
                        acceptedProposals.stream().map(Proposal::getId).toList()
                ).stream().collect(Collectors.toMap(m -> m.getProposal().getId(), m -> m, (a, b) -> a));

        List<Proposal> eligibleAccepted = new ArrayList<>();
        Map<UUID, List<Proposal>> proposalsPerProfile = new LinkedHashMap<>();

        for (Proposal proposal : acceptedProposals) {
            RelationshipMilestoneState rms = milestoneByProposal.get(proposal.getId());
            if (rms != null && (rms.getRelationshipOutcome() == RelationshipOutcome.BROKEN_CANCELLED
                    || rms.getRelationshipOutcome() == RelationshipOutcome.WITHDRAWN_OR_CLOSED)) {
                continue;
            }
            eligibleAccepted.add(proposal);
            if (proposal.getFromProfile() != null) {
                proposalsPerProfile.computeIfAbsent(proposal.getFromProfile().getId(), k -> new ArrayList<>()).add(proposal);
            }
            if (proposal.getToProfile() != null) {
                proposalsPerProfile.computeIfAbsent(proposal.getToProfile().getId(), k -> new ArrayList<>()).add(proposal);
            }
        }

        List<ConfirmationLockBackfillResponse.ConflictItem> conflicts = new ArrayList<>();
        Set<UUID> conflictProposalIds = new HashSet<>();
        for (Map.Entry<UUID, List<Proposal>> entry : proposalsPerProfile.entrySet()) {
            if (entry.getValue().size() > 1) {
                Proposal first = entry.getValue().get(0);
                UserProfile p = first.getFromProfile().getId().equals(entry.getKey())
                        ? first.getFromProfile()
                        : first.getToProfile();
                conflicts.add(ConfirmationLockBackfillResponse.ConflictItem.builder()
                        .profileId(entry.getKey())
                        .profileDisplayId(p != null ? p.getDisplayId() : null)
                        .proposalIds(entry.getValue().stream().map(Proposal::getId).toList())
                        .proposalBusinessIds(entry.getValue().stream().map(this::ref).toList())
                        .build());
                for (Proposal cp : entry.getValue()) {
                    conflictProposalIds.add(cp.getId());
                }
            }
        }

        Set<UUID> proposalsWithActiveOrPermanentLock = lockRepository.findProposalIdsWithActiveOrPermanentLock();
        List<ConfirmationLockBackfillResponse.UnlockedConfirmedProposalItem> unlockedConfirmedProposals = new ArrayList<>();
        for (Proposal proposal : eligibleAccepted) {
            if (!proposalsWithActiveOrPermanentLock.contains(proposal.getId())) {
                UserProfile fp = proposal.getFromProfile();
                UserProfile tp = proposal.getToProfile();
                String note = conflictProposalIds.contains(proposal.getId())
                        ? "Multi-ACCEPTED conflict — no lock row; resolve conflict first"
                        : "Legacy ACCEPTED rishta with no confirmation lock row";
                unlockedConfirmedProposals.add(ConfirmationLockBackfillResponse.UnlockedConfirmedProposalItem.builder()
                        .proposalId(proposal.getId())
                        .proposalBusinessId(ref(proposal))
                        .fromProfileId(fp != null ? fp.getId() : null)
                        .fromProfileDisplayId(fp != null ? fp.getDisplayId() : null)
                        .fromCandidateName(fp != null ? fp.getCandidateFirstName() : null)
                        .toProfileId(tp != null ? tp.getId() : null)
                        .toProfileDisplayId(tp != null ? tp.getDisplayId() : null)
                        .toCandidateName(tp != null ? tp.getCandidateFirstName() : null)
                        .status(proposal.getStatus().name())
                        .note(note)
                        .build());
            }
        }

        int locksToCreate = 0;
        int locksCreated = 0;
        Set<UUID> lockedProfileIds = new HashSet<>();
        List<Proposal> proposalsToLock = new ArrayList<>();

        for (Proposal proposal : eligibleAccepted) {
            UUID fromId = proposal.getFromProfile() != null ? proposal.getFromProfile().getId() : null;
            UUID toId = proposal.getToProfile() != null ? proposal.getToProfile().getId() : null;
            if (fromId == null || toId == null) {
                continue;
            }
            boolean fromAvailable = !lockRepository.existsActiveOrPermanentLock(fromId) && !lockedProfileIds.contains(fromId);
            boolean toAvailable = !lockRepository.existsActiveOrPermanentLock(toId) && !lockedProfileIds.contains(toId);
            if (!fromAvailable || !toAvailable) {
                continue;
            }
            RelationshipMilestoneState rms = milestoneByProposal.get(proposal.getId());
            boolean permanent = rms != null && rms.getRelationshipOutcome() == RelationshipOutcome.SUCCESSFULLY_COMPLETED;
            locksToCreate += fromId.equals(toId) ? 1 : 2;
            lockedProfileIds.add(fromId);
            lockedProfileIds.add(toId);
            proposalsToLock.add(proposal);

            if (!dryRun) {
                Instant now = Instant.now();
                List<UserProfile> pair = fromId.equals(toId)
                        ? List.of(proposal.getFromProfile())
                        : List.of(proposal.getFromProfile(), proposal.getToProfile());
                for (UserProfile profile : pair) {
                    ProfileAvailabilityLock lock = new ProfileAvailabilityLock();
                    lock.setProfile(profile);
                    lock.setProposal(proposal);
                    lock.setState(permanent ? ProfileAvailabilityLockState.PERMANENT : ProfileAvailabilityLockState.ACTIVE);
                    lock.setReason("Backfilled confirmation lock for " + ref(proposal));
                    lock.setLockedAt(now);
                    lock.setCreatedByActorType(LifecycleActorType.EMPLOYEE);
                    lock.setCreatedByEmployee(actor);
                    lockRepository.save(lock);
                    locksCreated++;
                    auditLogService.record(
                            permanent ? AuditAction.PROFILE_AVAILABILITY_PERMANENT : AuditAction.PROFILE_AVAILABILITY_LOCKED,
                            AuditEntityType.USER_PROFILE,
                            profile.getId(),
                            "Backfilled confirmation lock for confirmed rishta " + ref(proposal)
                    );
                }
            }
        }

        Set<UUID> pauseCandidateIds = new LinkedHashSet<>();
        if (!lockedProfileIds.isEmpty()) {
            for (Proposal p : proposalRepository.findUnpausedActiveProposalsForProfiles(
                    UUID.fromString("00000000-0000-0000-0000-000000000000"),
                    lockedProfileIds
            )) {
                pauseCandidateIds.add(p.getId());
            }
        }

        int proposalsPaused = 0;
        if (!dryRun && pauseOthers) {
            Instant now = Instant.now();
            for (Proposal proposal : proposalsToLock) {
                List<Proposal> paused = proposalRepository.findUnpausedActiveProposalsForProfiles(
                        proposal.getId(),
                        List.of(proposal.getFromProfile().getId(), proposal.getToProfile().getId())
                );
                for (Proposal other : paused) {
                    other.setPaused(true);
                    other.setPausedByProposal(proposal);
                    other.setPausedAt(now);
                    other.setPausedReason("Paused by legacy confirmation lock backfill for " + ref(proposal) + ". CRM review required.");
                    proposalRepository.save(other);
                    proposalsPaused++;
                    auditLogService.record(
                            AuditAction.PROPOSAL_PAUSED_BY_CONFIRMATION,
                            AuditEntityType.PROPOSAL,
                            other.getId(),
                            "Proposal " + ref(other) + " paused by legacy confirmation lock backfill for " + ref(proposal)
                    );
                }
            }
        }

        return ConfirmationLockBackfillResponse.builder()
                .dryRun(dryRun)
                .applied(!dryRun)
                .pauseConflictingActives(pauseOthers)
                .acceptedProposalsScanned(acceptedProposals.size())
                .locksToCreate(locksToCreate)
                .locksCreated(locksCreated)
                .conflictsCount(conflicts.size())
                .unlockedConfirmedProposalsCount(unlockedConfirmedProposals.size())
                .proposalsToPause(pauseCandidateIds.size())
                .proposalsPaused(proposalsPaused)
                .conflicts(conflicts)
                .unlockedConfirmedProposals(unlockedConfirmedProposals)
                .build();
    }

    private String ref(Proposal proposal) {
        if (proposal == null) return "unknown";
        return proposal.getBusinessId() != null ? proposal.getBusinessId() : String.valueOf(proposal.getId());
    }
}
