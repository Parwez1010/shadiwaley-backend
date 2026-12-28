package com.shadiwaley.server.crm.recommendation.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.crm.recommendation.application.service.CrmRecommendationService;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationFeedbackCategory;
import com.shadiwaley.server.crm.recommendation.domain.RecommendationStatus;
import com.shadiwaley.server.crm.recommendation.dto.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/crm/recommendations")
@RequiredArgsConstructor
public class CrmRecommendationController {

    private final CrmRecommendationService recommendationService;

    @PostMapping("/prepare")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RecommendationPreparationResponse> prepareRecommendation(
            @Valid @RequestBody PrepareRecommendationRequest request
    ) {
        RecommendationPreparationResponse response = recommendationService.prepareRecommendation(request);
        return ResponseFactory.success("Recommendation prepared successfully", response);
    }

    @PostMapping("/{id}/confirm-send")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<ConfirmManualSendResponse> confirmManualSend(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody ConfirmManualSendRequest request
    ) {
        ConfirmManualSendResponse response = recommendationService.confirmManualSend(recommendationId, request);
        return ResponseFactory.success("Manual WhatsApp send confirmed successfully", response);
    }

    @PostMapping("/{id}/feedback")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RecordFeedbackResponse> recordFeedback(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody RecordFeedbackRequest request
    ) {
        RecordFeedbackResponse response = recommendationService.recordCustomerFeedback(recommendationId, request);
        return ResponseFactory.success("Customer feedback recorded successfully", response);
    }

    @PostMapping("/{id}/interactions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<LogInteractionResponse> logInteraction(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody LogInteractionRequest request
    ) {
        LogInteractionResponse response = recommendationService.logInteraction(recommendationId, request);
        return ResponseFactory.success("Interaction logged successfully", response);
    }

    @PostMapping("/{id}/request-photos")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RequestAdditionalPhotosResponse> requestAdditionalPhotos(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody(required = false) RequestAdditionalPhotosRequest request
    ) {
        RequestAdditionalPhotosResponse response = recommendationService.requestAdditionalPhotos(
                recommendationId,
                request != null ? request : new RequestAdditionalPhotosRequest()
        );
        return ResponseFactory.success("Additional photo request processed successfully", response);
    }

    @PostMapping("/{id}/request-info")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RequestAdditionalInfoResponse> requestAdditionalInfo(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody RequestAdditionalInfoRequest request
    ) {
        RequestAdditionalInfoResponse response = recommendationService.requestAdditionalInfo(recommendationId, request);
        return ResponseFactory.success("Additional information requested successfully", response);
    }

    @PostMapping("/{id}/reconsider")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<ReconsiderRecommendationResponse> reconsiderRecommendation(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody ReconsiderRecommendationRequest request
    ) {
        ReconsiderRecommendationResponse response = recommendationService.reconsiderRecommendation(recommendationId, request);
        return ResponseFactory.success("Recommendation reconsidered and prepared successfully", response);
    }

    @PatchMapping("/{id}/follow-ups/{followUpId}/complete")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<LogInteractionResponse> completeFollowUp(
            @PathVariable("id") UUID recommendationId,
            @PathVariable("followUpId") UUID followUpId,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) RecommendationFeedbackCategory operationalOutcome
    ) {
        LogInteractionResponse response = recommendationService.completeRecommendationFollowUp(
                recommendationId,
                followUpId,
                outcome,
                operationalOutcome
        );
        return ResponseFactory.success("Follow-up completed successfully", response);
    }

    @GetMapping("/{id}/actions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RecommendationActionSummaryResponse> getRecommendationActions(
            @PathVariable("id") UUID recommendationId
    ) {
        RecommendationActionSummaryResponse response = recommendationService.getRecommendationActions(recommendationId);
        return ResponseFactory.success("Recommendation action summary retrieved successfully", response);
    }

    @GetMapping("/actions-readiness")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RecommendationActionReadinessResponse> getActionReadiness(
            @RequestParam UUID customerProfileId,
            @RequestParam UUID candidateProfileId
    ) {
        RecommendationActionReadinessResponse response = recommendationService.getActionReadiness(customerProfileId, candidateProfileId);
        return ResponseFactory.success("Action readiness retrieved successfully", response);
    }

    @PostMapping("/{id}/convert-to-formal-proposal")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<ConvertToFormalProposalResponse> convertToFormalProposal(
            @PathVariable("id") UUID recommendationId,
            @Valid @RequestBody ConvertToFormalProposalRequest request
    ) {
        ConvertToFormalProposalResponse response = recommendationService.convertToFormalProposal(recommendationId, request);
        return ResponseFactory.success("Recommendation successfully converted to formal proposal", response);
    }

    @PostMapping("/{id}/link-rishta-request")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<ConvertToFormalProposalResponse> linkRishtaRequest(
            @PathVariable("id") UUID recommendationId,
            @RequestParam UUID rishtaRequestId
    ) {
        ConvertToFormalProposalResponse response = recommendationService.linkRishtaRequest(recommendationId, rishtaRequestId);
        return ResponseFactory.success("Formal Rishta request linked successfully", response);
    }

    @GetMapping(value = "/{id}/card", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ResponseEntity<byte[]> getRecommendationCard(@PathVariable("id") UUID recommendationId) {
        byte[] imageBytes = recommendationService.generateCardImage(recommendationId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, MediaType.IMAGE_PNG_VALUE)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-cache, no-store, must-revalidate")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header(HttpHeaders.EXPIRES, "0")
                .body(imageBytes);
    }

    @GetMapping("/customer/{customerProfileId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<CustomerRecommendationPageResponse> getCustomerRecommendations(
            @PathVariable("customerProfileId") UUID customerProfileId,
            @RequestParam(required = false) RecommendationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        CustomerRecommendationPageResponse response = recommendationService.getCustomerRecommendations(
                customerProfileId,
                status,
                pageable
        );
        return ResponseFactory.success("Customer recommendation history retrieved successfully", response);
    }

    @GetMapping("/{id}/events")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
    public ApiResponse<RecommendationEventPageResponse> getRecommendationEvents(
            @PathVariable("id") UUID recommendationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        RecommendationEventPageResponse response = recommendationService.getRecommendationEvents(
                recommendationId,
                pageable
        );
        return ResponseFactory.success("Recommendation event history retrieved successfully", response);
    }
}
