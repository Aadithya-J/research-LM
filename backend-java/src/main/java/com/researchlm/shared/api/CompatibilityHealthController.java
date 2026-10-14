package com.researchlm.shared.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

/** Matches the Python service's public liveness contract at /api/health. */
@RestController
@RequestMapping("/api")
public class CompatibilityHealthController {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of(
                "status", "healthy",
                "timestamp", OffsetDateTime.now(ZoneOffset.UTC).toString()
        );
    }
}
