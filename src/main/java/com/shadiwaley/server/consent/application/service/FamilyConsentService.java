package com.shadiwaley.server.consent.application.service;

import com.shadiwaley.server.audit.application.service.AuditLogService;
import com.shadiwaley.server.audit.domain.AuditAction;
import com.shadiwaley.server.audit.domain.AuditEntityType;
import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.common.validation.TextEvidenceValidator;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.domain.ConsentAuthorizationStatus;
import com.shadiwaley.server.consent.domain.ConsentEvidenceSource;
import com.shadiwaley.server.consent.domain.ConsentVerificationMode;
import com.shadiwaley.server.consent.dto.FamilyConsentAuthorizationResponse;
import com.shadiwaley.server.consent.infrastructure.entity.FamilyConsentAuthorization;
import com.shadiwaley.server.consent.infrastructure.repository.FamilyConsentAuthorizationRepository;
import com.shadiwaley.server.crm.recommendation.infrastructure.entity.CrmMatchRecommendation;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import com.shadiwaley.server.mutualinterest.domain.CanonicalPairKey;
import com.shadiwaley.server.parent.domain.ParentRelation;
import com.shadiwaley.server.parent.infrastructure.entity.ParentProfile;
import com.shadiwaley.server.parent.infrastructure.repository.ParentProfileRepository;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.proposal.infrastructure.entity.Proposal;
import com.shadiwaley.server.rishta.infrastructure.entity.RishtaRequest;
import com.shadiwaley.server.user.infrastructure.entity.UserAccount;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FamilyConsentService {

    private static final String CONSENT_WITHDRAWN_FLAG = "WITHDRAWN";

    private final FamilyConsentAuthorizationRepository authorizationRepository;
    private final ParentProfileRepository parentProfileRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public FamilyConsentAuthorization recordCustomerOrGuardianAuthorization(
            UserProfile authorizingProfile,
            UserProfile counterpartyProfile,
            UUID actingUserId,
            boolean guardianConfirmed,
            String guardianNameInput,
            ParentRelation guardianRelationInput,
            AuthorizedActionType action,
            String consentScope,
            String idempotencyKey,
            CrmMatchRecommendation recommendation,
            Proposal proposal,
            RishtaRequest rishtaRequest
    ) {
        if (authorizingProfile == null || authorizingProfile.getUserAccount() == null) {
            throw new IllegalArgumentException("Authorizing profile is required");
        }
        if (!Objects.equals(authorizingProfile.getUserAccount().getId(), actingUserId)) {
            throw new LifecycleConflictException(
                    "UNAUTHORIZED_FAMILY_CONSENT",
                    "Customers cannot record consent or authorization on behalf of another family"
            );
        }

        ParentProfile parent = requireCompleteParentProfile(authorizingProfile);
        String pairKey = counterpartyProfile != null
                ? CanonicalPairKey.pairKey(authorizingProfile.getId(), counterpartyProfile.getId())
                : null;

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<FamilyConsentAuthorization> replay = authorizationRepository
                    .findByAuthorizingProfileIdAndIdempotencyKey(authorizingProfile.getId(), idempotencyKey.trim());
            if (replay.isPresent()) {
                return replay.get();
            }
        }

        if (pairKey != null && isWithdrawnForPairInternal(authorizingProfile.getId(), pairKey)) {
            // Owning family explicitly re-confirming via authenticated portal reactivates for this pair
            // unless profile-wide standing withdrawal is still active without explicit customer re-confirmation
        }

        if (guardianNameInput != null && !guardianNameInput.isBlank()
                && !guardianNameInput.trim().equalsIgnoreCase(parent.getParentName().trim())) {
            throw new IllegalArgumentException("Provided guardianName does not match registered Wali name: " + parent.getParentName());
        }
        if (guardianRelationInput != null && parent.getParentRelation() != null
                && guardianRelationInput != parent.getParentRelation()) {
            throw new IllegalArgumentException("Provided guardianRelation does not match registered Wali relation: " + parent.getParentRelation());
        }

        Instant now = Instant.now();
        LifecycleActorType actorType = guardianConfirmed ? LifecycleActorType.GUARDIAN : LifecycleActorType.CUSTOMER;
        ConsentVerificationMode mode = guardianConfirmed
                ? ConsentVerificationMode.GUARDIAN_CONFIRMED
                : ConsentVerificationMode.CUSTOMER_AUTHENTICATED;

        String effectiveScope = consentScope != null && !consentScope.isBlank()
                ? consentScope.trim()
                : action.name();
        String evidenceRef = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? "PORTAL:" + idempotencyKey.trim()
                : "PORTAL:" + action.name() + ":" + now.toEpochMilli();

        FamilyConsentAuthorization auth = new FamilyConsentAuthorization();
        auth.setAuthorizingProfile(authorizingProfile);
        auth.setAuthorizingUser(authorizingProfile.getUserAccount());
        auth.setCounterpartyProfile(counterpartyProfile);
        auth.setPairKey(pairKey);
        auth.setRecommendation(recommendation);
        auth.setProposal(proposal);
        auth.setRishtaRequest(rishtaRequest);
        auth.setActorType(actorType);
        auth.setActorUser(authorizingProfile.getUserAccount());
        auth.setActorDisplayName(guardianConfirmed
                ? parent.getParentName().trim() + " (Wali / Guardian)"
                : authorizingProfile.getCandidateFirstName());
        auth.setGuardianName(parent.getParentName().trim());
        auth.setGuardianRelation(parent.getParentRelation());
        auth.setAuthorizedAction(action);
        auth.setVerificationMode(mode);
        auth.setEvidenceSource(ConsentEvidenceSource.IN_APP_PORTAL);
        auth.setEvidenceReference(evidenceRef);
        auth.setConsentScope(effectiveScope);
        auth.setStatus(ConsentAuthorizationStatus.ACTIVE);
        auth.setAuthorizedAt(now);
        auth.setIdempotencyKey(idempotencyKey != null && !idempotencyKey.isBlank() ? idempotencyKey.trim() : null);

        FamilyConsentAuthorization saved = authorizationRepository.save(auth);
        supersedePreviousActive(authorizingProfile.getId(), pairKey, saved.getId());

        if (action == AuthorizedActionType.STANDING_WALI_CONSENT || isWithdrawnBaseline(parent)) {
            parent.setConsentType(mode.name());
            parent.setConsentStatus(mode.name());
            parent.setConsentEvidenceType(ConsentEvidenceSource.IN_APP_PORTAL.name());
            parent.setConsentEvidenceReference(evidenceRef);
            parent.setConsentRecordedAt(now);
            parent.setConsentRecordedByActorType(actorType);
            parent.setConsentRecordedByUser(authorizingProfile.getUserAccount());
            parent.setConsentRecordedByEmployee(null);
            parentProfileRepository.save(parent);
        } else if (parent.getConsentStatus() == null || "UNVERIFIED".equalsIgnoreCase(parent.getConsentStatus())) {
            parent.setConsentStatus(mode.name());
            parent.setConsentType(mode.name());
            parent.setConsentEvidenceType(ConsentEvidenceSource.IN_APP_PORTAL.name());
            parent.setConsentEvidenceReference(evidenceRef);
            parent.setConsentRecordedAt(now);
            parent.setConsentRecordedByActorType(actorType);
            parent.setConsentRecordedByUser(authorizingProfile.getUserAccount());
            parentProfileRepository.save(parent);
        }

        auditLogService.record(
                AuditAction.SYSTEM_ACTION,
                AuditEntityType.USER_PROFILE,
                authorizingProfile.getId(),
                "Family consent recorded (" + action.name() + ")",
                "authBusinessId=" + saved.getBusinessId() + ",mode=" + mode.name()
        );
        return saved;
    }

    @Transactional
    public FamilyConsentAuthorization recordCrmAssistedAuthorization(
            UserProfile authorizingProfile,
            UserProfile counterpartyProfile,
            EmployeeAccount employee,
            boolean waliConfirmed,
            String guardianNameInput,
            ParentRelation guardianRelationInput,
            String rawAuthorizationSource,
            String evidenceReference,
            String consentScope,
            AuthorizedActionType action,
            Instant authorizedAtInput,
            String idempotencyKey,
            CrmMatchRecommendation recommendation,
            Proposal proposal
    ) {
        if (authorizingProfile == null || authorizingProfile.getUserAccount() == null) {
            throw new IllegalArgumentException("Authorizing profile is required");
        }
        if (employee == null) {
            throw new LifecycleConflictException(
                    "EMPLOYEE_CONTEXT_REQUIRED",
                    "Authorized CRM employee context is required to record family consent"
            );
        }
        if (!waliConfirmed) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Explicit confirmation of Wali / family authorization is required"
            );
        }

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<FamilyConsentAuthorization> replay = authorizationRepository
                    .findByAuthorizingProfileIdAndIdempotencyKey(authorizingProfile.getId(), idempotencyKey.trim());
            if (replay.isPresent()) {
                return replay.get();
            }
        }

        ParentProfile parent = requireCompleteParentProfile(authorizingProfile);
        String pairKey = counterpartyProfile != null
                ? CanonicalPairKey.pairKey(authorizingProfile.getId(), counterpartyProfile.getId())
                : null;

        if (isWithdrawnBaseline(parent)) {
            throw new LifecycleConflictException(
                    "CONSENT_WITHDRAWN",
                    "Family/Wali has withdrawn standing consent. Only direct customer confirmation in the portal can reactivate it."
            );
        }
        if (pairKey != null && isMostRecentPairAuthWithdrawn(authorizingProfile.getId(), pairKey)) {
            throw new LifecycleConflictException(
                    "CONSENT_WITHDRAWN",
                    "Consent was withdrawn for this relationship. CRM cannot override withdrawal without customer re-confirmation."
            );
        }

        ConsentEvidenceSource evidenceSource = ConsentEvidenceSource.fromRaw(rawAuthorizationSource);
        if (evidenceSource == null || evidenceSource == ConsentEvidenceSource.LEGACY_RECORD) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Verifiable authorizationSource is required (PHONE_CALL, VOICE_NOTE, WHATSAPP_CONFIRMATION, IN_PERSON_MEETING, SIGNED_DOCUMENT)"
            );
        }

        String trimmedRef = validateStructuredEvidenceReference(evidenceReference);

        String registeredWaliName = parent.getParentName().trim();
        if (guardianNameInput != null && !guardianNameInput.isBlank()
                && !guardianNameInput.trim().equalsIgnoreCase(registeredWaliName)) {
            throw new IllegalArgumentException(
                    "Provided guardianName '" + guardianNameInput + "' does not match registered Wali name on file: " + registeredWaliName
            );
        }
        if (guardianRelationInput != null && parent.getParentRelation() != null
                && guardianRelationInput != parent.getParentRelation()) {
            throw new IllegalArgumentException(
                    "Provided guardianRelation '" + guardianRelationInput + "' does not match registered Wali relation on file: " + parent.getParentRelation()
            );
        }

        Instant now = Instant.now();
        Instant authorizedAt = authorizedAtInput != null ? authorizedAtInput : now;
        if (authorizedAt.isAfter(now.plus(5, ChronoUnit.MINUTES))) {
            throw new IllegalArgumentException("Authorization timestamp cannot be in the future");
        }

        String effectiveScope = consentScope != null && !consentScope.isBlank()
                ? consentScope.trim()
                : action.name();

        FamilyConsentAuthorization auth = new FamilyConsentAuthorization();
        auth.setAuthorizingProfile(authorizingProfile);
        auth.setAuthorizingUser(authorizingProfile.getUserAccount());
        auth.setCounterpartyProfile(counterpartyProfile);
        auth.setPairKey(pairKey);
        auth.setRecommendation(recommendation);
        auth.setProposal(proposal);
        auth.setActorType(LifecycleActorType.EMPLOYEE);
        auth.setActorEmployee(employee);
        auth.setActorDisplayName(employee.getFullName());
        auth.setGuardianName(registeredWaliName);
        auth.setGuardianRelation(parent.getParentRelation());
        auth.setAuthorizedAction(action);
        auth.setVerificationMode(ConsentVerificationMode.CRM_ATTESTED_WITH_EVIDENCE);
        auth.setEvidenceSource(evidenceSource);
        auth.setEvidenceReference(trimmedRef);
        auth.setConsentScope(effectiveScope);
        auth.setStatus(ConsentAuthorizationStatus.ACTIVE);
        auth.setAuthorizedAt(authorizedAt);
        auth.setIdempotencyKey(idempotencyKey != null && !idempotencyKey.isBlank() ? idempotencyKey.trim() : null);

        FamilyConsentAuthorization saved = authorizationRepository.save(auth);
        supersedePreviousActive(authorizingProfile.getId(), pairKey, saved.getId());

        if (parent.getConsentStatus() == null || "UNVERIFIED".equalsIgnoreCase(parent.getConsentStatus())) {
            parent.setConsentStatus(ConsentVerificationMode.CRM_ATTESTED_WITH_EVIDENCE.name());
            parent.setConsentType(ConsentVerificationMode.CRM_ATTESTED_WITH_EVIDENCE.name());
            parent.setConsentEvidenceType(evidenceSource.name());
            parent.setConsentEvidenceReference(trimmedRef);
            parent.setConsentRecordedAt(authorizedAt);
            parent.setConsentRecordedByActorType(LifecycleActorType.EMPLOYEE);
            parent.setConsentRecordedByEmployee(employee);
            parentProfileRepository.save(parent);
        }

        auditLogService.record(
                AuditAction.SYSTEM_ACTION,
                AuditEntityType.USER_PROFILE,
                authorizingProfile.getId(),
                "CRM recorded family authorization (" + action.name() + ")",
                "authBusinessId=" + saved.getBusinessId() + ",source=" + evidenceSource.name()
        );
        return saved;
    }

    public String validateStructuredEvidenceReference(String evidenceReference) {
        if (evidenceReference == null || evidenceReference.isBlank()) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Structured evidenceReference (e.g. call log ID, voice note ID, WhatsApp ref, meeting note) is required."
            );
        }
        String trimmed = evidenceReference.trim();
        if (TextEvidenceValidator.isMissingOrTrivial(trimmed, TextEvidenceValidator.DEFAULT_MIN_LENGTH)) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Structured evidenceReference is too short or trivial (minimum 4 meaningful characters required)."
            );
        }
        return trimmed;
    }

    public ConsentEvidenceSource validatePerSideEvidenceAndTimestamp(
            String authorizationSource,
            String evidenceReference,
            Instant authorizedAt
    ) {
        ConsentEvidenceSource source = ConsentEvidenceSource.fromRaw(authorizationSource);
        if (source == null || source == ConsentEvidenceSource.LEGACY_RECORD) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Verifiable evidence source is required per family side (PHONE_CALL, VOICE_NOTE, WHATSAPP_CONFIRMATION, IN_PERSON_MEETING, SIGNED_DOCUMENT)."
            );
        }
        if (authorizedAt == null) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Per-side authorization date/timestamp (authorizedAt) is required."
            );
        }
        if (authorizedAt.isAfter(Instant.now().plus(5, ChronoUnit.MINUTES))) {
            throw new IllegalArgumentException("Authorization timestamp cannot be in the future");
        }
        validateStructuredEvidenceReference(evidenceReference);
        return source;
    }

    public void validateFullStructuredWaliEvidence(
            String guardianName,
            ParentRelation guardianRelation,
            String authorizationSource,
            String evidenceReference,
            Instant authorizedAt
    ) {
        validatePerSideEvidenceAndTimestamp(authorizationSource, evidenceReference, authorizedAt);
        if (guardianName == null || guardianName.trim().length() < 2) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Wali / guardian name is required."
            );
        }
        if (guardianRelation == null) {
            throw new LifecycleConflictException(
                    "MISSING_AUTHORIZATION_EVIDENCE",
                    "Wali / guardian relation is required."
            );
        }
    }

    @Transactional
    public int withdrawConsent(
            UserProfile authorizingProfile,
            UserProfile counterpartyProfile,
            UUID specificAuthorizationId,
            String reason,
            LifecycleActorType actorType,
            UserAccount actorUser,
            EmployeeAccount actorEmployee
    ) {
        if (authorizingProfile == null) {
            throw new IllegalArgumentException("Authorizing profile is required");
        }
        if (reason == null || reason.trim().length() < 3) {
            throw new IllegalArgumentException("A clear withdrawal reason (minimum 3 characters) is required");
        }
        Instant now = Instant.now();
        String trimmedReason = reason.trim();

        int count = 0;
        if (specificAuthorizationId != null) {
            FamilyConsentAuthorization auth = authorizationRepository.findById(specificAuthorizationId)
                    .orElseThrow(() -> new EntityNotFoundException("Consent authorization not found"));
            if (!Objects.equals(auth.getAuthorizingProfile().getId(), authorizingProfile.getId())) {
                throw new LifecycleConflictException(
                        "UNAUTHORIZED_FAMILY_CONSENT",
                        "Cannot withdraw consent belonging to another family"
                );
            }
            if (auth.getStatus() == ConsentAuthorizationStatus.ACTIVE) {
                markWithdrawn(auth, now, trimmedReason, actorType, actorUser, actorEmployee);
                authorizationRepository.save(auth);
                count++;
            }
        } else if (counterpartyProfile != null) {
            String pairKey = CanonicalPairKey.pairKey(authorizingProfile.getId(), counterpartyProfile.getId());
            List<FamilyConsentAuthorization> activeList = authorizationRepository
                    .findByPairKeyAndAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(
                            pairKey,
                            authorizingProfile.getId(),
                            ConsentAuthorizationStatus.ACTIVE
                    );
            for (FamilyConsentAuthorization active : activeList) {
                markWithdrawn(active, now, trimmedReason, actorType, actorUser, actorEmployee);
                authorizationRepository.save(active);
                count++;
            }
            if (activeList.isEmpty()) {
                // Record an explicit WITHDRAWN marker so Parda & future progression remain blocked for this pair
                ParentProfile parent = parentProfileRepository.findByUserAccountId(authorizingProfile.getUserAccount().getId()).orElse(null);
                FamilyConsentAuthorization marker = new FamilyConsentAuthorization();
                marker.setAuthorizingProfile(authorizingProfile);
                marker.setAuthorizingUser(authorizingProfile.getUserAccount());
                marker.setCounterpartyProfile(counterpartyProfile);
                marker.setPairKey(pairKey);
                marker.setActorType(actorType);
                marker.setActorUser(actorUser);
                marker.setActorEmployee(actorEmployee);
                marker.setActorDisplayName(actorEmployee != null ? actorEmployee.getFullName() : authorizingProfile.getCandidateFirstName());
                marker.setGuardianName(parent != null ? parent.getParentName() : null);
                marker.setGuardianRelation(parent != null ? parent.getParentRelation() : null);
                marker.setAuthorizedAction(AuthorizedActionType.EXPRESS_INTEREST);
                marker.setVerificationMode(actorType == LifecycleActorType.EMPLOYEE
                        ? ConsentVerificationMode.CRM_ATTESTED_WITH_EVIDENCE
                        : ConsentVerificationMode.CUSTOMER_AUTHENTICATED);
                marker.setEvidenceSource(actorType == LifecycleActorType.EMPLOYEE
                        ? ConsentEvidenceSource.PHONE_CALL
                        : ConsentEvidenceSource.IN_APP_PORTAL);
                marker.setEvidenceReference("WITHDRAWAL:" + pairKey);
                marker.setConsentScope("PAIR_WITHDRAWAL");
                marker.setStatus(ConsentAuthorizationStatus.WITHDRAWN);
                marker.setAuthorizedAt(now);
                marker.setWithdrawnAt(now);
                marker.setWithdrawnReason(trimmedReason);
                marker.setWithdrawnByActorType(actorType);
                marker.setWithdrawnByUser(actorUser);
                marker.setWithdrawnByEmployee(actorEmployee);
                authorizationRepository.save(marker);
                count = 1;
            }
        } else {
            // Standing baseline withdrawal across profile
            List<FamilyConsentAuthorization> activeAll = authorizationRepository
                    .findByAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(
                            authorizingProfile.getId(),
                            ConsentAuthorizationStatus.ACTIVE
                    );
            for (FamilyConsentAuthorization active : activeAll) {
                markWithdrawn(active, now, trimmedReason, actorType, actorUser, actorEmployee);
                authorizationRepository.save(active);
                count++;
            }
            if (authorizingProfile.getUserAccount() != null) {
                parentProfileRepository.findByUserAccountId(authorizingProfile.getUserAccount().getId())
                        .ifPresent(parent -> {
                            parent.setConsentType(CONSENT_WITHDRAWN_FLAG);
                            parent.setConsentStatus(CONSENT_WITHDRAWN_FLAG);
                            parent.setConsentRecordedAt(now);
                            parent.setConsentRecordedByActorType(actorType);
                            parent.setConsentRecordedByUser(actorUser);
                            parent.setConsentRecordedByEmployee(actorEmployee);
                            parentProfileRepository.save(parent);
                        });
            }
        }

        auditLogService.record(
                AuditAction.SYSTEM_ACTION,
                AuditEntityType.USER_PROFILE,
                authorizingProfile.getId(),
                "Family consent withdrawn",
                "count=" + count + ",reason=" + trimmedReason
        );
        return count;
    }

    @Transactional(readOnly = true)
    public boolean hasActiveAuthorizationForPair(UserProfile authorizingProfile, UUID counterpartyProfileId) {
        if (authorizingProfile == null || authorizingProfile.getUserAccount() == null || counterpartyProfileId == null) {
            return false;
        }
        ParentProfile parent = parentProfileRepository.findByUserAccountId(authorizingProfile.getUserAccount().getId()).orElse(null);
        if (!isParentProfileComplete(parent) || isWithdrawnBaseline(parent)) {
            return false;
        }
        String pairKey = CanonicalPairKey.pairKey(authorizingProfile.getId(), counterpartyProfileId);
        List<FamilyConsentAuthorization> pairHistory = authorizationRepository
                .findByPairKeyAndAuthorizingProfileIdOrderByAuthorizedAtDesc(pairKey, authorizingProfile.getId());
        if (!pairHistory.isEmpty()) {
            for (FamilyConsentAuthorization entry : pairHistory) {
                if (entry.getStatus() == ConsentAuthorizationStatus.WITHDRAWN) {
                    return false;
                }
                if (entry.getStatus() == ConsentAuthorizationStatus.ACTIVE) {
                    return true;
                }
            }
            return false;
        }

        return !authorizationRepository
                .findByAuthorizingProfileIdAndAuthorizedActionAndStatusOrderByAuthorizedAtDesc(
                        authorizingProfile.getId(),
                        AuthorizedActionType.STANDING_WALI_CONSENT,
                        ConsentAuthorizationStatus.ACTIVE
                ).isEmpty();
    }

    @Transactional(readOnly = true)
    public Optional<FamilyConsentAuthorization> findLatestActiveAuthorizationForPair(
            UUID authorizingProfileId,
            UUID counterpartyProfileId
    ) {
        if (authorizingProfileId == null || counterpartyProfileId == null) {
            return Optional.empty();
        }
        String pairKey = CanonicalPairKey.pairKey(authorizingProfileId, counterpartyProfileId);
        return authorizationRepository
                .findByPairKeyAndAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(
                        pairKey,
                        authorizingProfileId,
                        ConsentAuthorizationStatus.ACTIVE
                )
                .stream()
                .findFirst();
    }

    @Transactional(readOnly = true)
    public boolean isConsentWithdrawnBetween(UUID profileAId, UUID profileBId) {
        if (profileAId == null || profileBId == null) {
            return false;
        }
        String pairKey = CanonicalPairKey.pairKey(profileAId, profileBId);
        return isWithdrawnForPairInternal(profileAId, pairKey) || isWithdrawnForPairInternal(profileBId, pairKey);
    }

    @Transactional(readOnly = true)
    public boolean isConsentWithdrawnForProfile(UserProfile profile) {
        if (profile == null || profile.getUserAccount() == null) {
            return false;
        }
        ParentProfile parent = parentProfileRepository.findByUserAccountId(profile.getUserAccount().getId()).orElse(null);
        return isWithdrawnBaseline(parent);
    }

    public ParentProfile requireCompleteParentProfile(UserProfile profile) {
        if (profile == null || profile.getUserAccount() == null) {
            throw new LifecycleConflictException(
                    "PARENT_PROFILE_REQUIRED",
                    "User profile account link is missing"
            );
        }
        ParentProfile parent = parentProfileRepository.findByUserAccountId(profile.getUserAccount().getId())
                .orElse(null);
        if (parent == null) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Profile " + profile.getDisplayId() + " has no registered Parent / Wali profile"
            );
        }
        if (parent.getParentName() == null || parent.getParentName().isBlank()
                || parent.getParentPhone() == null || parent.getParentPhone().isBlank()) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Registered Parent / Wali profile for " + profile.getDisplayId() + " is incomplete (name or phone missing)"
            );
        }
        return parent;
    }

    public boolean isParentProfileComplete(ParentProfile parent) {
        return parent != null
                && parent.getParentName() != null && !parent.getParentName().isBlank()
                && parent.getParentPhone() != null && !parent.getParentPhone().isBlank();
    }

    public boolean isWithdrawnBaseline(ParentProfile parent) {
        if (parent == null) {
            return false;
        }
        return CONSENT_WITHDRAWN_FLAG.equalsIgnoreCase(parent.getConsentType())
                || CONSENT_WITHDRAWN_FLAG.equalsIgnoreCase(parent.getConsentStatus());
    }

    @Transactional(readOnly = true)
    public List<FamilyConsentAuthorizationResponse> getLedgerForPair(UUID profileAId, UUID profileBId) {
        String pairKey = CanonicalPairKey.pairKey(profileAId, profileBId);
        return authorizationRepository.findByPairKeyOrderByAuthorizedAtDesc(pairKey)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FamilyConsentAuthorizationResponse> getAuthorizationsForProfile(UUID profileId) {
        return authorizationRepository
                .findByAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(profileId, ConsentAuthorizationStatus.ACTIVE)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public FamilyConsentAuthorizationResponse toResponse(FamilyConsentAuthorization auth) {
        return FamilyConsentAuthorizationResponse.builder()
                .id(auth.getId())
                .businessId(auth.getBusinessId())
                .authorizingProfileId(auth.getAuthorizingProfile().getId())
                .authorizingProfileBusinessId(auth.getAuthorizingProfile().getDisplayId())
                .counterpartyProfileId(auth.getCounterpartyProfile() != null ? auth.getCounterpartyProfile().getId() : null)
                .counterpartyProfileBusinessId(auth.getCounterpartyProfile() != null ? auth.getCounterpartyProfile().getDisplayId() : null)
                .pairKey(auth.getPairKey())
                .recommendationId(auth.getRecommendation() != null ? auth.getRecommendation().getId() : null)
                .proposalId(auth.getProposal() != null ? auth.getProposal().getId() : null)
                .rishtaRequestId(auth.getRishtaRequest() != null ? auth.getRishtaRequest().getId() : null)
                .actorType(auth.getActorType())
                .actorDisplayName(auth.getActorDisplayName())
                .guardianName(auth.getGuardianName())
                .guardianRelation(auth.getGuardianRelation())
                .authorizedAction(auth.getAuthorizedAction())
                .verificationMode(auth.getVerificationMode())
                .evidenceSource(auth.getEvidenceSource())
                .evidenceReference(auth.getEvidenceReference())
                .consentScope(auth.getConsentScope())
                .status(auth.getStatus())
                .authorizedAt(auth.getAuthorizedAt())
                .withdrawnAt(auth.getWithdrawnAt())
                .withdrawnReason(auth.getWithdrawnReason())
                .build();
    }

    private boolean isWithdrawnForPairInternal(UUID authorizingProfileId, String pairKey) {
        List<FamilyConsentAuthorization> history = authorizationRepository
                .findByPairKeyAndAuthorizingProfileIdOrderByAuthorizedAtDesc(pairKey, authorizingProfileId);
        if (history.isEmpty()) {
            return false;
        }
        return history.get(0).getStatus() == ConsentAuthorizationStatus.WITHDRAWN;
    }

    private boolean isMostRecentPairAuthWithdrawn(UUID authorizingProfileId, String pairKey) {
        return isWithdrawnForPairInternal(authorizingProfileId, pairKey);
    }

    private void supersedePreviousActive(UUID authorizingProfileId, String pairKey, UUID newAuthId) {
        if (pairKey == null) {
            return;
        }
        List<FamilyConsentAuthorization> existing = authorizationRepository
                .findByPairKeyAndAuthorizingProfileIdAndStatusOrderByAuthorizedAtDesc(
                        pairKey,
                        authorizingProfileId,
                        ConsentAuthorizationStatus.ACTIVE
                );
        for (FamilyConsentAuthorization prev : existing) {
            if (!Objects.equals(prev.getId(), newAuthId)) {
                prev.setStatus(ConsentAuthorizationStatus.SUPERSEDED);
                prev.setSupersededById(newAuthId);
                authorizationRepository.save(prev);
            }
        }
    }

    private void markWithdrawn(
            FamilyConsentAuthorization auth,
            Instant now,
            String reason,
            LifecycleActorType actorType,
            UserAccount actorUser,
            EmployeeAccount actorEmployee
    ) {
        auth.setStatus(ConsentAuthorizationStatus.WITHDRAWN);
        auth.setWithdrawnAt(now);
        auth.setWithdrawnReason(reason);
        auth.setWithdrawnByActorType(actorType);
        auth.setWithdrawnByUser(actorUser);
        auth.setWithdrawnByEmployee(actorEmployee);
    }
}
