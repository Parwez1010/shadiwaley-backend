package com.shadiwaley.server.mutualinterest.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.consent.dto.WithdrawConsentRequest;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestConversionService;
import com.shadiwaley.server.mutualinterest.application.service.MutualInterestService;
import com.shadiwaley.server.mutualinterest.domain.MutualInterestState;
import com.shadiwaley.server.mutualinterest.dto.ConvertMutualInterestRequest;
import com.shadiwaley.server.mutualinterest.dto.MutualInterestPairResponse;
import com.shadiwaley.server.mutualinterest.dto.RecordCrmMutualDecisionRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/crm/mutual-interest")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
public class AdminMutualInterestController {

    private final MutualInterestService mutualInterestService;
    private final MutualInterestConversionService mutualInterestConversionService;

    @GetMapping("/pair")
    public ResponseEntity<ApiResponse<MutualInterestPairResponse>> getPair(
            @RequestParam UUID profileAId,
            @RequestParam UUID profileBId
    ) {
        return ResponseEntity.ok(ResponseFactory.success(
                "Mutual interest pair retrieved",
                mutualInterestService.getAdminPairView(profileAId, profileBId)
        ));
    }

    @GetMapping("/customer/{customerProfileId}")
    public ResponseEntity<ApiResponse<Page<MutualInterestPairResponse>>> listCustomerPairs(
            @PathVariable UUID customerProfileId,
            @RequestParam(required = false) MutualInterestState state,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ResponseFactory.success(
                "Customer mutual interest pairs retrieved",
                mutualInterestService.listAdminPairsForCustomer(customerProfileId, state, page, size)
        ));
    }

    @PostMapping("/decision")
    public ResponseEntity<ApiResponse<MutualInterestPairResponse>> recordDecision(
            @RequestBody RecordCrmMutualDecisionRequest request
    ) {
        return ResponseEntity.ok(ResponseFactory.success(
                "Family decision recorded",
                mutualInterestService.recordCrmDecision(request)
        ));
    }

    @PostMapping("/consent/withdraw")
    public ResponseEntity<ApiResponse<MutualInterestPairResponse>> withdrawConsent(
            @RequestBody WithdrawConsentRequest request
    ) {
        return ResponseEntity.ok(ResponseFactory.success(
                "Family consent withdrawn",
                mutualInterestService.withdrawConsentViaCrm(request)
        ));
    }

    @PostMapping("/{pairId}/convert-to-proposal")
    public ResponseEntity<ApiResponse<MutualInterestPairResponse>> convertToFormalProposal(
            @PathVariable UUID pairId,
            @RequestBody(required = false) ConvertMutualInterestRequest request
    ) {
        return ResponseEntity.ok(ResponseFactory.success(
                "Mutual interest converted to canonical formal proposal",
                mutualInterestConversionService.convertMutualPairToFormalProposal(pairId, request)
        ));
    }
}
