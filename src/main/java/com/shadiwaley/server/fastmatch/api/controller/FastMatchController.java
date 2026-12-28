package com.shadiwaley.server.fastmatch.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.fastmatch.application.service.FastMatchService;
import com.shadiwaley.server.fastmatch.dto.request.FastMatchShareRequest;
import com.shadiwaley.server.fastmatch.dto.request.RecordMutualInterestShortcutRequest;
import com.shadiwaley.server.fastmatch.dto.request.RecordPairWaliConsentRequest;
import com.shadiwaley.server.fastmatch.dto.request.ToggleShortlistRequest;
import com.shadiwaley.server.fastmatch.dto.response.*;
import com.shadiwaley.server.mutualinterest.dto.MutualInterestPairResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/fast-matches")
@RequiredArgsConstructor
public class FastMatchController {

    private final FastMatchService fastMatchService;

    @GetMapping("/families")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<List<FastMatchFamilyOptionResponse>> families(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "40") int limit
    ) {
        return ResponseFactory.success(
                "CRM families fetched successfully",
                fastMatchService.listFamilies(search, limit)
        );
    }

    @GetMapping("/suggestions/{customerProfileId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<FastMatchPageResponse> suggestions(
            @PathVariable UUID customerProfileId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String maslak,
            @RequestParam(required = false) String education,
            @RequestParam(required = false) Integer minAge,
            @RequestParam(required = false) Integer maxAge,
            @RequestParam(required = false) Boolean verifiedOnly,
            @RequestParam(required = false) Boolean shortlistedOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return ResponseFactory.success(
                "Ranked match suggestions fetched successfully",
                fastMatchService.getSuggestions(
                        customerProfileId, search, district, maslak, education,
                        minAge, maxAge, verifiedOnly, shortlistedOnly, page, size
                )
        );
    }

    @GetMapping("/shortlist")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT','OPS_MANAGER')")
    public ApiResponse<ShortlistPageResponse> shortlist(
            @RequestParam(required = false) UUID customerProfileId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseFactory.success(
                "MATCHING shortlist fetched successfully",
                fastMatchService.getShortlist(customerProfileId, search, page, size)
        );
    }

    @PostMapping("/shortlist")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<ShortlistItemResponse> addToShortlist(
            @Valid @RequestBody ToggleShortlistRequest request
    ) {
        return ResponseFactory.success(
                "Candidate added to MATCHING shortlist",
                fastMatchService.addToShortlist(request)
        );
    }

    @DeleteMapping("/shortlist/{shortlistId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<Void> removeFromShortlist(@PathVariable UUID shortlistId) {
        fastMatchService.removeFromShortlist(shortlistId);
        return ResponseFactory.success("Candidate removed from shortlist", null);
    }

    @PostMapping("/shortlist/remove")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<Void> removePairFromShortlist(@Valid @RequestBody ToggleShortlistRequest request) {
        fastMatchService.removePairFromShortlist(request.getCustomerProfileId(), request.getCandidateProfileId());
        return ResponseFactory.success("Candidate removed from shortlist", null);
    }

    @PostMapping("/share-whatsapp")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<FastMatchShareResponse> shareOnWhatsApp(
            @Valid @RequestBody FastMatchShareRequest request
    ) {
        return ResponseFactory.success(
                "Match prepared and shared via WhatsApp dispatch path",
                fastMatchService.shareOnWhatsApp(request)
        );
    }

    @PostMapping("/wali-consent")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<PairWaliConsentShortcutResponse> recordWaliConsent(
            @Valid @RequestBody RecordPairWaliConsentRequest request
    ) {
        return ResponseFactory.success(
                "Wali consent recorded in FamilyConsentService",
                fastMatchService.recordWaliConsent(request)
        );
    }

    @PostMapping("/mutual-interest")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','CRM_AGENT')")
    public ApiResponse<MutualInterestPairResponse> recordMutualInterest(
            @Valid @RequestBody RecordMutualInterestShortcutRequest request
    ) {
        return ResponseFactory.success(
                "Mutual interest recorded via MatchInterestPair service",
                fastMatchService.recordMutualInterest(request)
        );
    }
}
