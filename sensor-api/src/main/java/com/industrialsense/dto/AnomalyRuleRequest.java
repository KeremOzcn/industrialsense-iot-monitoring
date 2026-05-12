package com.industrialsense.dto;

import com.industrialsense.model.Severity;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

public record AnomalyRuleRequest(
        @NotNull(message = "minThreshold is required") Double minThreshold,
        @NotNull(message = "maxThreshold is required") Double maxThreshold,
        @NotNull(message = "severity is required") Severity severity
) {
    @AssertTrue(message = "minThreshold must be strictly less than maxThreshold")
    public boolean isRangeValid() {
        return minThreshold != null && maxThreshold != null && minThreshold < maxThreshold;
    }
}
