package com.shadiwaley.server.crm.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.crm.application.service.CrmCancellationReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/rishta-pipeline/{proposalId}/cancellation-review")
@RequiredArgsConstructor
public class CrmCancellationReviewController {
    private final CrmCancellationReviewService reviews;

    public record Acknowledgement(@NotBlank @Size(max = 80) String cancellationReference,
                                  @Size(max = 500) String internalNote) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT', 'OPS_MANAGER')")
    public ApiResponse<CrmCancellationReviewService.Review> get(@PathVariable UUID proposalId) {
        return ResponseFactory.success("Cancellation review loaded", reviews.get(proposalId));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT', 'OPS_MANAGER')")
    public ApiResponse<CrmCancellationReviewService.Review> acknowledge(
            @PathVariable UUID proposalId, @Valid @RequestBody Acknowledgement request) {
        return ResponseFactory.success("Cancellation review acknowledged",
                reviews.acknowledge(proposalId, request.cancellationReference(), request.internalNote()));
    }
}
