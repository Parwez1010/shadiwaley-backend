package com.shadiwaley.server.mutualinterest.api.controller;

import com.shadiwaley.server.common.exception.LifecycleConflictException;
import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.consent.application.service.FamilyConsentService;
import com.shadiwaley.server.consent.domain.AuthorizedActionType;
import com.shadiwaley.server.consent.dto.CustomerConsentConfirmRequest;
import com.shadiwaley.server.consent.dto.FamilyConsentAuthorizationResponse;
import com.shadiwaley.server.consent.dto.WithdrawConsentRequest;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.dto.CustomerMutualInterestResponse;
import com.shadiwaley.server.profile.infrastructure.entity.UserProfile;
import com.shadiwaley.server.profile.infrastructure.repository.UserProfileRepository;
import com.shadiwaley.server.proposal.domain.LifecycleActorType;
import com.shadiwaley.server.security.AuthUser;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer/mutual-interest")
@RequiredArgsConstructor
public class CustomerMutualInterestController {

    private final MutualInterestService mutualInterestService;
    private final FamilyConsentService familyConsentService;
    private final UserProfileRepository userProfileRepository;

    @GetMapping("/pair/{targetProfileId}")
    public ResponseEntity<ApiResponse<CustomerMutualInterestResponse>> getPair(
            @PathVariable UUID targetProfileId
    ) {
        return ResponseEntity.ok(ResponseFactory.success(
                "Mutual interest status retrieved",
                mutualInterestService.getCustomerPairSummary(targetProfileId)
        ));
    }

    @PostMapping("/{targetProfileId}/interest")
    public ResponseEntity<ApiResponse<CustomerMutualInterestResponse>> expressInterest(
            @PathVariable UUID targetProfileId,
            @RequestBody(required = false) CustomerConsentConfirmRequest request
    ) {
        CustomerConsentConfirmRequest effective = request != null ? request : new CustomerConsentConfirmRequest();
        if (!effective.isWaliAuthorizationConfirmed()) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Please confirm Family / Wali authorization before expressing mutual interest"
            );
        }
        return ResponseEntity.ok(ResponseFactory.success(
                "Interest and family authorization recorded",
                mutualInterestService.expressCustomerInterest(
                        targetProfileId,
                        effective.isGuardianConfirmed(),
                        effective.getGuardianName(),
                        effective.getGuardianRelation(),
                        effective.getConsentScope(),
                        effective.getIdempotencyKey()
                )
        ));
    }

    @PostMapping("/{targetProfileId}/withdraw")
    public ResponseEntity<ApiResponse<CustomerMutualInterestResponse>> withdrawInterest(
            @PathVariable UUID targetProfileId,
            @RequestBody(required = false) WithdrawConsentRequest request
    ) {
        String reason = request != null ? request.getReason() : null;
        return ResponseEntity.ok(ResponseFactory.success(
                "Interest and pair consent withdrawn",
                mutualInterestService.withdrawCustomerInterestOrConsent(targetProfileId, reason)
        ));
    }

    @GetMapping("/consent")
    public ResponseEntity<ApiResponse<List<FamilyConsentAuthorizationResponse>>> getMyAuthorizations() {
        UUID currentUserId = AuthUser.getCurrentUserId();
        UserProfile myProfile = userProfileRepository.findByUserAccountId(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found"));
        return ResponseEntity.ok(ResponseFactory.success(
                "Family authorizations retrieved",
                familyConsentService.getAuthorizationsForProfile(myProfile.getId())
        ));
    }

    @PostMapping("/consent/standing")
    public ResponseEntity<ApiResponse<FamilyConsentAuthorizationResponse>> recordStandingWaliConsent(
            @RequestBody(required = false) CustomerConsentConfirmRequest request
    ) {
        UUID currentUserId = AuthUser.getCurrentUserId();
        UserProfile myProfile = userProfileRepository.findByUserAccountId(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found"));
        CustomerConsentConfirmRequest effective = request != null ? request : new CustomerConsentConfirmRequest();
        if (!effective.isWaliAuthorizationConfirmed()) {
            throw new LifecycleConflictException(
                    "GUARDIAN_AUTHORIZATION_REQUIRED",
                    "Please confirm Family / Wali authorization"
            );
        }
        var saved = familyConsentService.recordCustomerOrGuardianAuthorization(
                myProfile,
                null,
                currentUserId,
                effective.isGuardianConfirmed(),
                effective.getGuardianName(),
                effective.getGuardianRelation(),
                AuthorizedActionType.STANDING_WALI_CONSENT,
                effective.getConsentScope() != null ? effective.getConsentScope() : "STANDING_WALI_CONSENT",
                effective.getIdempotencyKey(),
                null,
                null,
                null
        );
        return ResponseEntity.ok(ResponseFactory.success(
                "Standing Family / Wali authorization recorded",
                familyConsentService.toResponse(saved)
        ));
    }

    @PostMapping("/consent/withdraw")
    public ResponseEntity<ApiResponse<Integer>> withdrawConsent(
            @RequestBody WithdrawConsentRequest request
    ) {
        UUID currentUserId = AuthUser.getCurrentUserId();
        UserProfile myProfile = userProfileRepository.findByUserAccountId(currentUserId)
                .orElseThrow(() -> new EntityNotFoundException("Profile not found"));

        if (request != null && request.getAuthorizingProfileId() != null
                && !Objects.equals(request.getAuthorizingProfileId(), myProfile.getId())) {
            throw new LifecycleConflictException(
                    "UNAUTHORIZED_FAMILY_CONSENT",
                    "Customers cannot withdraw consent on behalf of another family"
            );
        }

        UserProfile counterparty = request != null && request.getCounterpartyProfileId() != null
                ? userProfileRepository.findById(request.getCounterpartyProfileId())
                        .orElseThrow(() -> new EntityNotFoundException("Counterparty profile not found"))
                : null;

        int updated = familyConsentService.withdrawConsent(
                myProfile,
                counterparty,
                request != null ? request.getAuthorizationId() : null,
                request != null ? request.getReason() : null,
                LifecycleActorType.CUSTOMER,
                myProfile.getUserAccount(),
                null
        );
        return ResponseEntity.ok(ResponseFactory.success("Consent withdrawn", updated));
    }
}
