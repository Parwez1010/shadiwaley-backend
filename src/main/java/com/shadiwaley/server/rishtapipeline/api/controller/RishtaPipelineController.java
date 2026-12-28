package com.shadiwaley.server.rishtapipeline.api.controller;

import com.shadiwaley.server.availability.dto.request.ConfirmationLockBackfillRequest;
import com.shadiwaley.server.availability.dto.request.ResumePausedProposalRequest;
import com.shadiwaley.server.availability.dto.response.ConfirmationLockBackfillResponse;
import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.milestone.domain.MilestonePipelineFilter;
import com.shadiwaley.server.proposal.domain.ProposalSourceType;
import com.shadiwaley.server.proposal.domain.ProposalStatus;
import com.shadiwaley.server.rishta.dto.response.RishtaRequestResponse;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaPipelineService;
import com.shadiwaley.server.rishtapipeline.application.service.RishtaReconciliationService;
import com.shadiwaley.server.rishtapipeline.domain.RishtaLifecyclePhaseFilter;
import com.shadiwaley.server.rishtapipeline.domain.RishtaPipelineStage;
import com.shadiwaley.server.rishtapipeline.dto.request.AddRishtaPipelineNoteRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.AssignPipelineOwnerRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.BulkAssignPipelineRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.CreatePipelineFollowUpRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.LegacyCaseBackfillRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.ReassignAgentProposalsRequest;
import com.shadiwaley.server.rishtapipeline.dto.request.UpdateRishtaPipelineStageRequest;
import com.shadiwaley.server.rishtapipeline.dto.response.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/rishta-pipeline")
@RequiredArgsConstructor
public class RishtaPipelineController {

    private final RishtaPipelineService pipelineService;
    private final RishtaReconciliationService reconciliationService;

    @GetMapping("/reconciliation-report")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<RishtaReconciliationReportResponse> getReconciliationReport() {
        return ResponseFactory.success(
                "Read-only rishta reconciliation report generated successfully",
                reconciliationService.generateDryRunReport()
        );
    }

    @GetMapping("/reconciliation-overview")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<RishtaReconciliationOverviewResponse> getReconciliationOverview() {
        return ResponseFactory.success(
                "Read-only reconciliation and ACCEPTED conflict overview generated successfully",
                pipelineService.getReconciliationOverview()
        );
    }

    @GetMapping("/fixed-rishtas-without-lock")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','OPS_MANAGER')")
    public ApiResponse<ConfirmationLockBackfillResponse> getFixedRishtasWithoutLockReport() {
        return ResponseFactory.success(
                "Fixed rishtas with no lock report generated successfully",
                pipelineService.getFixedRishtasWithoutLockReport()
        );
    }


    @GetMapping("/{proposalId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<RishtaPipelineDetailResponse> getPipelineItem(
            @PathVariable UUID proposalId
    ) {
        return ResponseFactory.success(
                "Pipeline detail fetched successfully",
                pipelineService.getPipelineDetail(proposalId)
        );
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<RishtaPipelinePageResponse> getPipeline(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RishtaPipelineStage stage,
            @RequestParam(required = false) ProposalStatus status,
            @RequestParam(required = false) UUID crmEmployeeId,
            @RequestParam(required = false) UUID fromProfileId,
            @RequestParam(required = false) UUID toProfileId,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String side,
            @RequestParam(required = false) String planCode,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String subscriptionStatus,
            @RequestParam(required = false) Boolean overdueOnly,
            @RequestParam(required = false) Boolean unassignedOnly,
            @RequestParam(required = false) ProposalSourceType sourceType,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "lastActivityAt,desc") String sort,
            @RequestParam(required = false) MilestonePipelineFilter milestoneFilter,
            @RequestParam(required = false, defaultValue = "ACTIVE") RishtaLifecyclePhaseFilter phase,
            @RequestParam(required = false) Boolean pausedOnly,
            @RequestParam(required = false) Boolean needsReconciliationOnly
    ) {
        return ResponseFactory.success(
                "Rishta pipeline fetched successfully",
                pipelineService.getPipeline(
                        page,
                        size,
                        search,
                        stage,
                        status,
                        crmEmployeeId,
                        fromProfileId,
                        toProfileId,
                        district,
                        side,
                        planCode,
                        paymentStatus,
                        subscriptionStatus,
                        overdueOnly,
                        unassignedOnly,
                        needsReconciliationOnly,
                        sourceType,
                        fromDate,
                        toDate,
                        sort,
                        milestoneFilter,
                        (phase != null ? phase : RishtaLifecyclePhaseFilter.ACTIVE).toLifecyclePhase(),
                        pausedOnly
                )
        );
    }

    @GetMapping(value = "/export", produces = "text/csv")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','OPS_MANAGER')")
    public void exportCsv(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RishtaPipelineStage stage,
            @RequestParam(required = false) ProposalStatus status,
            @RequestParam(required = false) UUID crmEmployeeId,
            @RequestParam(required = false) UUID fromProfileId,
            @RequestParam(required = false) UUID toProfileId,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String side,
            @RequestParam(required = false) String planCode,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String subscriptionStatus,
            @RequestParam(required = false) Boolean overdueOnly,
            @RequestParam(required = false) Boolean unassignedOnly,
            @RequestParam(required = false) Boolean needsReconciliationOnly,
            @RequestParam(required = false) ProposalSourceType sourceType,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "lastActivityAt,desc") String sort,
            @RequestParam(required = false) MilestonePipelineFilter milestoneFilter,
            @RequestParam(required = false, defaultValue = "ACTIVE") RishtaLifecyclePhaseFilter phase,
            @RequestParam(required = false) Boolean pausedOnly,
            @RequestParam(required = false, defaultValue = "false") boolean includeParentNames,
            @RequestParam(required = false) String sensitiveExportReason,
            HttpServletResponse response
    ) throws IOException {
        RishtaPipelineService.CsvExportPlan plan = pipelineService.prepareCsvExport(
                search, stage, status, crmEmployeeId, fromProfileId, toProfileId,
                district, side, planCode, paymentStatus, subscriptionStatus,
                overdueOnly, unassignedOnly, needsReconciliationOnly,
                sourceType, fromDate, toDate, sort, milestoneFilter,
                (phase != null ? phase : RishtaLifecyclePhaseFilter.ACTIVE).toLifecyclePhase(),
                pausedOnly,
                includeParentNames,
                sensitiveExportReason
        );

        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rishta-pipeline-export.csv\"");
        response.setHeader("X-Export-Truncated", String.valueOf(plan.truncated()));
        response.setHeader("X-Export-Max-Rows", String.valueOf(RishtaPipelineService.MAX_CSV_EXPORT_ROWS));

        int exported = pipelineService.writeCsvRows(plan, response.getOutputStream());
        pipelineService.recordCsvExportAudit(
                plan.actor(),
                plan.filterSummary(),
                exported,
                plan.truncated(),
                plan.includeParentNames(),
                plan.sensitiveExportReason()
        );
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<RishtaPipelineSummaryResponse> getSummary(
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(required = false) UUID crmEmployeeId
    ) {
        return ResponseFactory.success(
                "Pipeline summary fetched successfully",
                pipelineService.getSummary(fromDate, toDate, crmEmployeeId)
        );
    }

    @GetMapping("/kanban")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<RishtaPipelineKanbanResponse> getKanban(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) RishtaPipelineStage stage,
            @RequestParam(required = false) ProposalStatus status,
            @RequestParam(required = false) MilestonePipelineFilter milestoneFilter,
            @RequestParam(required = false) ProposalSourceType sourceType,
            @RequestParam(required = false) Boolean unassignedOnly,
            @RequestParam(required = false) UUID crmEmployeeId,
            @RequestParam(required = false) UUID fromProfileId,
            @RequestParam(required = false) UUID toProfileId,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String side,
            @RequestParam(required = false) String planCode,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String subscriptionStatus,
            @RequestParam(required = false) Boolean overdueOnly,
            @RequestParam(required = false) Boolean needsReconciliationOnly,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false, defaultValue = "ACTIVE") RishtaLifecyclePhaseFilter phase,
            @RequestParam(required = false) Boolean pausedOnly,
            @RequestParam(defaultValue = "0") int columnPage,
            @RequestParam(defaultValue = "20") int columnSize,
            @RequestParam(required = false) RishtaPipelineStage targetStage
    ) {
        return ResponseFactory.success(
                "Pipeline kanban fetched successfully",
                pipelineService.getKanban(
                        search,
                        stage,
                        status,
                        milestoneFilter,
                        sourceType,
                        crmEmployeeId,
                        fromProfileId,
                        toProfileId,
                        district,
                        side,
                        planCode,
                        paymentStatus,
                        subscriptionStatus,
                        overdueOnly,
                        unassignedOnly,
                        needsReconciliationOnly,
                        fromDate,
                        toDate,
                        sort,
                        (phase != null ? phase : RishtaLifecyclePhaseFilter.ACTIVE).toLifecyclePhase(),
                        pausedOnly,
                        columnPage,
                        columnSize,
                        targetStage
                )
        );
    }

    @PatchMapping("/{proposalId}/stage")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<RishtaPipelineStageUpdateResponse> updateStage(
            @PathVariable UUID proposalId,
            @Valid @RequestBody UpdateRishtaPipelineStageRequest request
    ) {
        return ResponseFactory.success(
                "Pipeline stage updated successfully",
                pipelineService.updateStage(proposalId, request)
        );
    }

    @PostMapping("/{proposalId}/notes")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<RishtaPipelineNoteResponse> addNote(
            @PathVariable UUID proposalId,
            @Valid @RequestBody AddRishtaPipelineNoteRequest request
    ) {
        return ResponseFactory.success(
                "Pipeline note added successfully",
                pipelineService.addNote(proposalId, request)
        );
    }

    @PostMapping("/{proposalId}/follow-up")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<PipelineFollowUpResponse> createFollowUp(
            @PathVariable UUID proposalId,
            @Valid @RequestBody CreatePipelineFollowUpRequest request
    ) {
        return ResponseFactory.success(
                "Pipeline follow-up created successfully",
                pipelineService.createFollowUp(proposalId, request)
        );
    }

    @PatchMapping("/{proposalId}/assign")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<RishtaPipelineItemResponse> assignOwner(
            @PathVariable UUID proposalId,
            @Valid @RequestBody(required = false) AssignPipelineOwnerRequest request
    ) {
        return ResponseFactory.success(
                "Proposal owner assigned successfully",
                pipelineService.assignOwner(proposalId, request != null ? request : new AssignPipelineOwnerRequest())
        );
    }

    @PostMapping("/bulk-assign/preview")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<BulkAssignPipelinePreviewResponse> previewBulkAssign(
            @RequestBody(required = false) BulkAssignPipelineRequest request
    ) {
        return ResponseFactory.success(
                "Bulk assignment preview computed",
                pipelineService.previewBulkAssign(request)
        );
    }

    @PostMapping("/bulk-assign")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<BulkAssignPipelineResponse> bulkAssign(
            @Valid @RequestBody BulkAssignPipelineRequest request
    ) {
        return ResponseFactory.success(
                "Bulk assignment completed",
                pipelineService.bulkAssign(request)
        );
    }

    @PostMapping("/reassign-agent")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<BulkAssignPipelineResponse> reassignFromAgent(
            @Valid @RequestBody ReassignAgentProposalsRequest request
    ) {
        return ResponseFactory.success(
                request.isDryRun()
                        ? "Agent leave coverage dry-run computed"
                        : "Agent portfolio reassignment completed",
                pipelineService.reassignFromAgent(request)
        );
    }

    @PostMapping("/backfill-primary-cases")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<LegacyCaseBackfillResponse> backfillLegacyPrimaryCases(
            @Valid @RequestBody(required = false) LegacyCaseBackfillRequest request
    ) {
        LegacyCaseBackfillRequest resolved = request != null ? request : new LegacyCaseBackfillRequest();
        return ResponseFactory.success(
                resolved.isDryRun()
                        ? "Legacy CRM case backfill dry-run completed"
                        : "Legacy CRM case backfill completed",
                pipelineService.backfillLegacyPrimaryCases(resolved)
        );
    }

    @PostMapping("/{proposalId}/resume")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<RishtaPipelineItemResponse> resumePausedProposal(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) ResumePausedProposalRequest request
    ) {
        return ResponseFactory.success(
                "Paused proposal resumed successfully",
                pipelineService.resumePausedProposal(proposalId, request)
        );
    }

    @PostMapping("/rishta-requests/{requestId}/resume")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<RishtaRequestResponse> resumePausedRishtaRequest(
            @PathVariable UUID requestId,
            @RequestBody(required = false) ResumePausedProposalRequest request
    ) {
        return ResponseFactory.success(
                "Paused rishta request resumed successfully",
                pipelineService.resumePausedRishtaRequest(requestId, request)
        );
    }

    @PostMapping("/rishta-requests/{requestId}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<RishtaRequestResponse> cancelPausedRishtaRequest(
            @PathVariable UUID requestId,
            @RequestBody(required = false) ResumePausedProposalRequest request
    ) {
        return ResponseFactory.success(
                "Paused rishta request cancelled successfully",
                pipelineService.cancelPausedRishtaRequest(requestId, request)
        );
    }

    @PostMapping("/backfill-confirmation-locks")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN')")
    public ApiResponse<ConfirmationLockBackfillResponse> backfillConfirmationLocks(
            @RequestBody(required = false) ConfirmationLockBackfillRequest request
    ) {
        ConfirmationLockBackfillRequest resolved = request != null ? request : new ConfirmationLockBackfillRequest();
        return ResponseFactory.success(
                resolved.isDryRun()
                        ? "Confirmation lock backfill dry-run completed"
                        : "Confirmation lock backfill completed",
                pipelineService.backfillConfirmationLocks(resolved)
        );
    }

}