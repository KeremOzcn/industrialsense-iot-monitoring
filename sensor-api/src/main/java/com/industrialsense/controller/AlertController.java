package com.industrialsense.controller;

import com.industrialsense.dto.AnomalyAlertResponse;
import com.industrialsense.dto.ApiResponse;
import com.industrialsense.service.EmailAlertService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alerts")
@RequiredArgsConstructor
@Tag(name = "Alerts", description = "Anomaly email alert audit trail")
@SecurityRequirement(name = "bearerAuth")
public class AlertController {

    private final EmailAlertService emailAlertService;

    @GetMapping
    @Operation(summary = "List anomaly alert emails sent by the system, most recent first")
    public ResponseEntity<ApiResponse<Page<AnomalyAlertResponse>>> getAlerts(
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                emailAlertService.getAlerts(pageable), "Alerts retrieved successfully"));
    }
}
