package com.shadiwaley.server.crm.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.crm.application.service.CrmOperationsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/crm/operations")
@RequiredArgsConstructor
public class CrmOperationsController {
    private final CrmOperationsService operations;

    @GetMapping("/queue")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT', 'OPS_MANAGER')")
    public ApiResponse<CrmOperationsService.QueuePage> queue(@ModelAttribute CrmOperationsService.QueueFilter filter) {
        return ResponseFactory.success("Work queue loaded", operations.queue(filter));
    }

    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT', 'OPS_MANAGER')")
    public ApiResponse<CrmOperationsService.Analytics> analytics(@ModelAttribute CrmOperationsService.AnalyticsFilter filter) {
        return ResponseFactory.success("CRM analytics loaded", operations.analytics(filter));
    }
}
