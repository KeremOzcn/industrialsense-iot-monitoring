package com.industrialsense.controller;

import com.industrialsense.dto.ApiResponse;
import com.industrialsense.dto.SensorReadingResponse;
import com.industrialsense.service.SensorReadingService;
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
@RequestMapping("/api/anomalies")
@RequiredArgsConstructor
@Tag(name = "Anomalies", description = "Cross-sensor anomaly monitoring")
@SecurityRequirement(name = "bearerAuth")
public class AnomalyController {

    private final SensorReadingService readingService;

    @GetMapping
    @Operation(summary = "List all anomalous readings across all sensors")
    public ResponseEntity<ApiResponse<Page<SensorReadingResponse>>> getAllAnomalies(
            @PageableDefault(size = 50, sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                readingService.getAllAnomalies(pageable), "Anomalies retrieved successfully"));
    }
}
