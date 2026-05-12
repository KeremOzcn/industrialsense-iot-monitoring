package com.industrialsense;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Smoke test that verifies the Spring application context loads successfully.
 *
 * <p>Uses the {@code test} profile to disable the sensor simulator and use
 * an in-memory H2 database.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class IndustrialSenseApplicationTests {

    /**
     * Verifies that the application context starts without errors.
     * A failing context load indicates misconfigured beans, missing
     * dependencies, or broken auto-configuration.
     */
    @Test
    void contextLoads() {
        // If we reach here, the context loaded successfully
    }
}
