package com.industrialsense.controller;

import com.industrialsense.dto.AnomalyRuleRequest;
import com.industrialsense.dto.AnomalyRuleResponse;
import com.industrialsense.dto.ApiResponse;
import com.industrialsense.dto.BulkReadingSubmissionRequest;
import com.industrialsense.dto.ReadingSubmissionRequest;
import com.industrialsense.dto.SensorOverviewResponse;
import com.industrialsense.dto.SensorReadingResponse;
import com.industrialsense.dto.SensorRegistrationRequest;
import com.industrialsense.dto.SensorResponse;
import com.industrialsense.service.SensorReadingService;
import com.industrialsense.service.SensorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sensors")
@RequiredArgsConstructor
@Tag(name = "Sensors", description = "Sensor registration and reading management")
@SecurityRequirement(name = "bearerAuth")
public class SensorController {

    private final SensorService sensorService;
    private final SensorReadingService readingService;

    @PostMapping
    @Operation(summary = "Register a new sensor")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Sensor registered"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation error"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    public ResponseEntity<ApiResponse<SensorResponse>> registerSensor(
            @Valid @RequestBody SensorRegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(sensorService.registerSensor(request), "Sensor registered successfully"));
    }

    @GetMapping
    @Operation(summary = "List all registered sensors (paginated)")
    public ResponseEntity<ApiResponse<Page<SensorResponse>>> getAllSensors(
            @PageableDefault(size = 50, sort = "name") @NonNull Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(sensorService.getAllSensors(pageable), "Sensors retrieved successfully"));
    }

    @PostMapping("/{id}/readings")
    @Operation(summary = "Submit a sensor reading")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Reading recorded"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Sensor not found")
    })
    public ResponseEntity<ApiResponse<SensorReadingResponse>> submitReading(
            @Parameter(description = "Sensor ID") @PathVariable("id") Long id,
            @Valid @RequestBody ReadingSubmissionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(readingService.submitReading(id, request), "Reading submitted successfully"));
    }

    @PostMapping("/readings/bulk")
    @Operation(summary = "Submit readings for multiple sensors in a single request",
            description = "Intended for high-frequency clients (e.g. the sensor simulator) to stay "
                    + "well under the per-client rate limit instead of one request per sensor.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Readings recorded"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation error")
    })
    public ResponseEntity<ApiResponse<List<SensorReadingResponse>>> submitBulkReadings(
            @Valid @RequestBody BulkReadingSubmissionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(readingService.submitBulkReadings(request.readings()),
                        "Readings submitted successfully"));
    }

    @GetMapping("/overview")
    @Operation(summary = "Get all sensors paired with their latest reading",
            description = "Intended for dashboards — one call instead of one per sensor.")
    public ResponseEntity<ApiResponse<List<SensorOverviewResponse>>> getSensorsOverview() {
        return ResponseEntity.ok(ApiResponse.success(readingService.getSensorsOverview(), "Overview retrieved successfully"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a sensor by ID")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Sensor found"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Sensor not found")
    })
    public ResponseEntity<ApiResponse<SensorResponse>> getSensorById(
            @Parameter(description = "Sensor ID") @PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.success(SensorResponse.from(sensorService.getSensorById(id)), "Sensor retrieved successfully"));
    }

    @GetMapping("/{id}/readings")
    @Operation(summary = "Get readings for a sensor, optionally filtered to anomalies only")
    public ResponseEntity<ApiResponse<Page<SensorReadingResponse>>> getReadings(
            @Parameter(description = "Sensor ID") @PathVariable("id") Long id,
            @Parameter(description = "When true, return only anomalous readings")
            @RequestParam(name = "anomalyOnly", required = false) Boolean anomalyOnly,
            @PageableDefault(size = 50, sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                readingService.getReadings(id, anomalyOnly, pageable), "Readings retrieved successfully"));
    }

    @GetMapping("/{id}/rules")
    @Operation(summary = "List all anomaly rules for a sensor")
    public ResponseEntity<ApiResponse<List<AnomalyRuleResponse>>> getRules(
            @Parameter(description = "Sensor ID") @PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.success(sensorService.getRulesForSensor(id), "Rules retrieved successfully"));
    }

    @PostMapping("/{id}/rules")
    @Operation(summary = "Add an anomaly threshold rule to a sensor")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Rule created"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation error"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Sensor not found")
    })
    public ResponseEntity<ApiResponse<AnomalyRuleResponse>> createRule(
            @Parameter(description = "Sensor ID") @PathVariable("id") Long id,
            @Valid @RequestBody AnomalyRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(sensorService.createRule(id, request), "Rule created successfully"));
    }

    @DeleteMapping("/{id}/rules/{ruleId}")
    @Operation(summary = "Delete an anomaly rule")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "Rule deleted"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Rule or sensor not found")
    })
    public ResponseEntity<Void> deleteRule(
            @Parameter(description = "Sensor ID") @PathVariable("id") Long id,
            @Parameter(description = "Rule ID") @PathVariable("ruleId") Long ruleId) {
        sensorService.deleteRule(id, ruleId);
        return ResponseEntity.noContent().build();
    }
}
