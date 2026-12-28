package com.shadiwaley.server.milestone.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.milestone.application.service.RelationshipMilestoneService;
import com.shadiwaley.server.milestone.dto.request.*;
import com.shadiwaley.server.milestone.dto.response.AdminRelationshipMilestoneResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/rishta-pipeline/{proposalId}/milestones")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
@RequiredArgsConstructor
public class AdminRelationshipMilestoneController {

    private final RelationshipMilestoneService milestoneService;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT', 'OPS_MANAGER')")
    public ApiResponse<AdminRelationshipMilestoneResponse> getMilestones(@PathVariable UUID proposalId) {
        return ResponseFactory.success(
                "Relationship milestones fetched successfully",
                milestoneService.getAdminView(proposalId)
        );
    }

    @PostMapping("/discussion")
    public ApiResponse<AdminRelationshipMilestoneResponse> updateDiscussion(
            @PathVariable UUID proposalId,
            @Valid @RequestBody UpdateDiscussionRequest request
    ) {
        return ResponseFactory.success(
                "Discussion state updated successfully",
                milestoneService.updateDiscussionByAdmin(proposalId, request)
        );
    }

    @PostMapping("/meetings")
    public ApiResponse<AdminRelationshipMilestoneResponse> proposeMeeting(
            @PathVariable UUID proposalId,
            @Valid @RequestBody ProposeMeetingRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting proposed successfully",
                milestoneService.proposeMeetingByAdmin(proposalId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/confirm")
    public ApiResponse<AdminRelationshipMilestoneResponse> confirmMeeting(
            @PathVariable UUID proposalId,
            @PathVariable UUID meetingId,
            @Valid @RequestBody ConfirmMilestoneSideRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting confirmation recorded",
                milestoneService.confirmMeetingByAdmin(proposalId, meetingId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/reschedule")
    public ApiResponse<AdminRelationshipMilestoneResponse> rescheduleMeeting(
            @PathVariable UUID proposalId,
            @PathVariable UUID meetingId,
            @Valid @RequestBody RescheduleMeetingRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting rescheduled",
                milestoneService.rescheduleMeetingByAdmin(proposalId, meetingId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/complete")
    public ApiResponse<AdminRelationshipMilestoneResponse> completeMeeting(
            @PathVariable UUID proposalId,
            @PathVariable UUID meetingId,
            @Valid @RequestBody CompleteMeetingRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting completed",
                milestoneService.completeMeetingByAdmin(proposalId, meetingId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/cancel")
    public ApiResponse<AdminRelationshipMilestoneResponse> cancelMeeting(
            @PathVariable UUID proposalId,
            @PathVariable UUID meetingId,
            @RequestBody(required = false) CancelMilestoneRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting cancelled",
                milestoneService.cancelMeetingByAdmin(proposalId, meetingId, request != null ? request : new CancelMilestoneRequest())
        );
    }

    @PostMapping("/engagement/start-discussion")
    public ApiResponse<AdminRelationshipMilestoneResponse> startEngagementDiscussion(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) StartEngagementDiscussionRequest request
    ) {
        return ResponseFactory.success(
                "Engagement discussion started",
                milestoneService.startEngagementDiscussionByAdmin(proposalId, request)
        );
    }

    @PostMapping("/engagement/propose")
    public ApiResponse<AdminRelationshipMilestoneResponse> proposeEngagement(
            @PathVariable UUID proposalId,
            @Valid @RequestBody ProposeEngagementRequest request
    ) {
        return ResponseFactory.success(
                "Engagement date proposed",
                milestoneService.proposeEngagementByAdmin(proposalId, request)
        );
    }

    @PostMapping("/engagement/confirm")
    public ApiResponse<AdminRelationshipMilestoneResponse> confirmEngagement(
            @PathVariable UUID proposalId,
            @Valid @RequestBody ConfirmMilestoneSideRequest request
    ) {
        return ResponseFactory.success(
                "Engagement confirmation recorded",
                milestoneService.confirmEngagementByAdmin(proposalId, request)
        );
    }

    @PostMapping("/engagement/postpone")
    public ApiResponse<AdminRelationshipMilestoneResponse> postponeEngagement(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) PostponeEngagementRequest request
    ) {
        return ResponseFactory.success(
                "Engagement postponed — fresh confirmation required",
                milestoneService.postponeEngagementByAdmin(proposalId, request)
        );
    }

    @PostMapping("/engagement/complete")
    public ApiResponse<AdminRelationshipMilestoneResponse> completeEngagement(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) CompleteEngagementRequest request
    ) {
        return ResponseFactory.success(
                "Engagement completed",
                milestoneService.completeEngagementByAdmin(proposalId, request)
        );
    }

    @PostMapping("/engagement/cancel")
    public ApiResponse<AdminRelationshipMilestoneResponse> cancelEngagement(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) CancelMilestoneRequest request
    ) {
        return ResponseFactory.success(
                "Engagement cancelled",
                milestoneService.cancelEngagementByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/start-discussion")
    public ApiResponse<AdminRelationshipMilestoneResponse> startNikahDiscussion(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) StartNikahDiscussionRequest request
    ) {
        return ResponseFactory.success(
                "Nikah discussion started",
                milestoneService.startNikahDiscussionByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/propose")
    public ApiResponse<AdminRelationshipMilestoneResponse> proposeNikah(
            @PathVariable UUID proposalId,
            @Valid @RequestBody ProposeNikahRequest request
    ) {
        return ResponseFactory.success(
                "Nikah date proposed",
                milestoneService.proposeNikahByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/confirm")
    public ApiResponse<AdminRelationshipMilestoneResponse> confirmNikah(
            @PathVariable UUID proposalId,
            @Valid @RequestBody ConfirmMilestoneSideRequest request
    ) {
        return ResponseFactory.success(
                "Nikah confirmation recorded",
                milestoneService.confirmNikahByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/postpone")
    public ApiResponse<AdminRelationshipMilestoneResponse> postponeNikah(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) PostponeNikahRequest request
    ) {
        return ResponseFactory.success(
                "Nikah postponed — fresh confirmations required",
                milestoneService.postponeNikahByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/cancel")
    public ApiResponse<AdminRelationshipMilestoneResponse> cancelNikah(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) CancelMilestoneRequest request
    ) {
        return ResponseFactory.success(
                "Nikah milestone cancelled",
                milestoneService.cancelNikahByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/report-completion")
    public ApiResponse<AdminRelationshipMilestoneResponse> reportNikahCompletion(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) ReportNikahCompletionRequest request
    ) {
        return ResponseFactory.success(
                "Nikah completion reported (pending verification)",
                milestoneService.reportNikahCompletionByAdmin(proposalId, request)
        );
    }

    @PostMapping("/nikah/verify")
    public ApiResponse<AdminRelationshipMilestoneResponse> verifyNikahCompletion(
            @PathVariable UUID proposalId,
            @Valid @RequestBody VerifyNikahCompletionRequest request
    ) {
        return ResponseFactory.success(
                "Nikah completion verification reviewed",
                milestoneService.verifyNikahCompletionByAdmin(proposalId, request)
        );
    }

    @PostMapping("/outcome/close-success")
    public ApiResponse<AdminRelationshipMilestoneResponse> closeRelationshipSuccess(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) CloseRelationshipSuccessRequest request
    ) {
        return ResponseFactory.success(
                "Relationship closed as verified marriage success",
                milestoneService.closeRelationshipSuccessByAdmin(proposalId, request)
        );
    }

    @PostMapping("/outcome/close-broken")
    public ApiResponse<AdminRelationshipMilestoneResponse> closeRelationshipBroken(
            @PathVariable UUID proposalId,
            @RequestBody(required = false) CloseRelationshipBrokenRequest request
    ) {
        return ResponseFactory.success(
                "Relationship closed as broken/cancelled",
                milestoneService.closeRelationshipBrokenByAdmin(proposalId, request)
        );
    }

    @PostMapping("/outcome/correct")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ApiResponse<AdminRelationshipMilestoneResponse> correctOutcome(
            @PathVariable UUID proposalId,
            @Valid @RequestBody CorrectOutcomeRequest request
    ) {
        return ResponseFactory.success(
                "Relationship outcome corrected with audit log",
                milestoneService.correctOutcomeByAdmin(proposalId, request)
        );
    }
}
