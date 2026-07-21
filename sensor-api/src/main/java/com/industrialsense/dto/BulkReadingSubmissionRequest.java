package com.industrialsense.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BulkReadingSubmissionRequest(
        @NotEmpty(message = "At least one reading is required")
        @Size(max = 200, message = "At most 200 readings per request")
        @Valid
        List<BulkReadingItem> readings
) {}
