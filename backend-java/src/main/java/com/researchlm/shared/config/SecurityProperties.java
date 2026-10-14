package com.researchlm.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "security")
public record SecurityProperties(
        Jwt jwt,
        Refresh refresh,
        RateLimit rateLimit
) {
    public record Jwt(String secret, long accessTokenMinutes) {}
    public record Refresh(long refreshTokenDays) {}
    public record RateLimit(int requestsPerMinute) {}
}
