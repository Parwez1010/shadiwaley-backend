package com.shadiwaley.server.revenue.api.controller;

import com.shadiwaley.server.common.response.*;
import com.shadiwaley.server.revenue.application.service.PlanPricingService;
import com.shadiwaley.server.revenue.dto.request.PublishPriceRequest;
import com.shadiwaley.server.revenue.dto.response.PlanVersionResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/revenue/plans/{code}/versions")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
@RequiredArgsConstructor
public class PlanPricingController {
    private final PlanPricingService pricing;
    @GetMapping public ApiResponse<List<PlanVersionResponse>> history(@PathVariable String code) {
        return ResponseFactory.success("Price versions fetched", pricing.history(code));
    }
    @PostMapping public ApiResponse<PlanVersionResponse> publish(@PathVariable String code,
            @Valid @RequestBody PublishPriceRequest request) {
        return ResponseFactory.success("Price published", pricing.publish(code, request));
    }
}
