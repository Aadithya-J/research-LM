package com.researchlm.shared.security;

import com.researchlm.shared.exception.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Authenticates calls made by the Next.js BFF to internal compatibility routes. */
@Component
public class InternalApiKeyGuard {

    private final String configuredKey;

    public InternalApiKeyGuard(@Value("${app.internal-api-key:}") String configuredKey) {
        this.configuredKey = configuredKey == null ? "" : configuredKey.trim();
    }

    public void require(HttpServletRequest request) {
        if (configuredKey.isBlank()) {
            throw new UnauthorizedException("Internal API key is not configured");
        }

        String suppliedKey = request.getHeader("X-Internal-Api-Key");
        if (suppliedKey == null || suppliedKey.isBlank()) {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
                suppliedKey = authorization.substring(7).trim();
            }
        }

        if (suppliedKey == null || !MessageDigest.isEqual(
                configuredKey.getBytes(StandardCharsets.UTF_8),
                suppliedKey.getBytes(StandardCharsets.UTF_8))) {
            throw new UnauthorizedException("Invalid internal API key");
        }
    }
}
