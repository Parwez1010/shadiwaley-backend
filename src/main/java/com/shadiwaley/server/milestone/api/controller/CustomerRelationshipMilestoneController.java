package com.shadiwaley.server.milestone.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.milestone.application.service.RelationshipMilestoneService;
import com.shadiwaley.server.milestone.dto.request.*;
import com.shadiwaley.server.milestone.dto.response.CustomerRelationshipMilestoneResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer/proposals/{requestOrProposalId}/milestones")
@RequiredArgsConstructor
public class CustomerRelationshipMilestoneController {

    private final RelationshipMilestoneService milestoneService;

    @GetMapping
    public ApiResponse<CustomerRelationshipMilestoneResponse> getMilestones(@PathVariable UUID requestOrProposalId) {
        return ResponseFactory.success(
                "Relationship milestones fetched successfully",
                milestoneService.getCustomerView(requestOrProposalId)
        );
    }

    @PostMapping("/discussion")
    public ApiResponse<CustomerRelationshipMilestoneResponse> updateDiscussion(
            @PathVariable UUID requestOrProposalId,
            @Valid @RequestBody UpdateDiscussionRequest request
    ) {
        return ResponseFactory.success(
                "Discussion state updated",
                milestoneService.updateDiscussionByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/meetings")
    public ApiResponse<CustomerRelationshipMilestoneResponse> proposeMeeting(
            @PathVariable UUID requestOrProposalId,
            @Valid @RequestBody ProposeMeetingRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting proposed",
                milestoneService.proposeMeetingByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/confirm")
    public ApiResponse<CustomerRelationshipMilestoneResponse> confirmMeeting(
            @PathVariable UUID requestOrProposalId,
            @PathVariable UUID meetingId,
            @RequestBody(required = false) ConfirmMilestoneSideRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting confirmed by your family",
                milestoneService.confirmMeetingByCustomer(requestOrProposalId, meetingId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/reschedule")
    public ApiResponse<CustomerRelationshipMilestoneResponse> rescheduleMeeting(
            @PathVariable UUID requestOrProposalId,
            @PathVariable UUID meetingId,
            @Valid @RequestBody RescheduleMeetingRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting rescheduled",
                milestoneService.rescheduleMeetingByCustomer(requestOrProposalId, meetingId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/complete")
    public ApiResponse<CustomerRelationshipMilestoneResponse> completeMeeting(
            @PathVariable UUID requestOrProposalId,
            @PathVariable UUID meetingId,
            @Valid @RequestBody CompleteMeetingRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting outcome recorded",
                milestoneService.completeMeetingByCustomer(requestOrProposalId, meetingId, request)
        );
    }

    @PostMapping("/meetings/{meetingId}/cancel")
    public ApiResponse<CustomerRelationshipMilestoneResponse> cancelMeeting(
            @PathVariable UUID requestOrProposalId,
            @PathVariable UUID meetingId,
            @RequestBody(required = false) CancelMilestoneRequest request
    ) {
        return ResponseFactory.success(
                "Family meeting cancelled",
                milestoneService.cancelMeetingByCustomer(requestOrProposalId, meetingId, request)
        );
    }

    @PostMapping("/engagement/start-discussion")
    public ApiResponse<CustomerRelationshipMilestoneResponse> startEngagementDiscussion(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) StartEngagementDiscussionRequest request
    ) {
        return ResponseFactory.success(
                "Engagement discussion started",
                milestoneService.startEngagementDiscussionByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/engagement/propose")
    public ApiResponse<CustomerRelationshipMilestoneResponse> proposeEngagement(
            @PathVariable UUID requestOrProposalId,
            @Valid @RequestBody ProposeEngagementRequest request
    ) {
        return ResponseFactory.success(
                "Engagement date proposed",
                milestoneService.proposeEngagementByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/engagement/confirm")
    public ApiResponse<CustomerRelationshipMilestoneResponse> confirmEngagement(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) ConfirmMilestoneSideRequest request
    ) {
        return ResponseFactory.success(
                "Engagement confirmation recorded",
                milestoneService.confirmEngagementByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/engagement/postpone")
    public ApiResponse<CustomerRelationshipMilestoneResponse> postponeEngagement(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) PostponeEngagementRequest request
    ) {
        return ResponseFactory.success(
                "Engagement postponed",
                milestoneService.postponeEngagementByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/engagement/complete")
    public ApiResponse<CustomerRelationshipMilestoneResponse> completeEngagement(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) CompleteEngagementRequest request
    ) {
        return ResponseFactory.success(
                "Engagement completed",
                milestoneService.completeEngagementByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/engagement/cancel")
    public ApiResponse<CustomerRelationshipMilestoneResponse> cancelEngagement(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) CancelMilestoneRequest request
    ) {
        return ResponseFactory.success(
                "Engagement cancelled",
                milestoneService.cancelEngagementByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/nikah/start-discussion")
    public ApiResponse<CustomerRelationshipMilestoneResponse> startNikahDiscussion(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) StartNikahDiscussionRequest request
    ) {
        return ResponseFactory.success(
                "Nikah discussion started",
                milestoneService.startNikahDiscussionByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/nikah/propose")
    public ApiResponse<CustomerRelationshipMilestoneResponse> proposeNikah(
            @PathVariable UUID requestOrProposalId,
            @Valid @RequestBody ProposeNikahRequest request
    ) {
        return ResponseFactory.success(
                "Nikah date proposed",
                milestoneService.proposeNikahByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/nikah/confirm")
    public ApiResponse<CustomerRelationshipMilestoneResponse> confirmNikah(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) ConfirmMilestoneSideRequest request
    ) {
        return ResponseFactory.success(
                "Nikah confirmation recorded",
                milestoneService.confirmNikahByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/nikah/postpone")
    public ApiResponse<CustomerRelationshipMilestoneResponse> postponeNikah(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) PostponeNikahRequest request
    ) {
        return ResponseFactory.success(
                "Nikah postponed",
                milestoneService.postponeNikahByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/nikah/cancel")
    public ApiResponse<CustomerRelationshipMilestoneResponse> cancelNikah(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) CancelMilestoneRequest request
    ) {
        return ResponseFactory.success(
                "Nikah cancelled",
                milestoneService.cancelNikahByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/nikah/report-completion")
    public ApiResponse<CustomerRelationshipMilestoneResponse> reportNikahCompletion(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) ReportNikahCompletionRequest request
    ) {
        return ResponseFactory.success(
                "Nikah completion reported for verification",
                milestoneService.reportNikahCompletionByCustomer(requestOrProposalId, request)
        );
    }

    @PostMapping("/outcome/close-broken")
    public ApiResponse<CustomerRelationshipMilestoneResponse> closeRelationshipBroken(
            @PathVariable UUID requestOrProposalId,
            @RequestBody(required = false) CloseRelationshipBrokenRequest request
    ) {
        return ResponseFactory.success(
                "Relationship closed",
                milestoneService.closeRelationshipBrokenByCustomer(requestOrProposalId, request)
        );
    }
}
