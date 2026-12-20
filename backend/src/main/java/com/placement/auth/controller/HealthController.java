package com.placement.auth.controller;

import com.placement.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Public readiness check endpoint.
 */
@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "Health", description = "Service readiness checks")
public class HealthController {

    @GetMapping
    @Operation(summary = "Check backend service health")
    public ResponseEntity<ApiResponse<Map<String, String>>> health() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Placement Management API is running",
                Map.of(
                        "status", "UP",
                        "service", "placement-management-system"
                )
        ));
    }
}
