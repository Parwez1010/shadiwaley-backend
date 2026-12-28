package com.shadiwaley.server.crm.api.controller;

import com.shadiwaley.server.common.response.ApiResponse;
import com.shadiwaley.server.common.response.ResponseFactory;
import com.shadiwaley.server.crm.application.service.CrmInboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/crm/inbox")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CRM_AGENT')")
@RequiredArgsConstructor
public class CrmInboxController {
    private final CrmInboxService inbox;

    @GetMapping
    public ApiResponse<CrmInboxService.Inbox> list(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return ResponseFactory.success("CRM inbox loaded", inbox.list(page, size));
    }

    @PatchMapping("/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable UUID id) {
        inbox.markRead(id);
        return ResponseFactory.success("Notification read", null);
    }

    @PatchMapping("/read-all")
    public ApiResponse<Void> markAllRead() {
        inbox.markAllRead();
        return ResponseFactory.success("Notifications read", null);
    }
}
