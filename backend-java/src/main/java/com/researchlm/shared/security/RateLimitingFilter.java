package com.researchlm.shared.security;

import com.researchlm.shared.config.SecurityProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitingFilter.class);

    private final int requestsPerMinute;
    private final StringRedisTemplate redisTemplate;

    public RateLimitingFilter(SecurityProperties properties, StringRedisTemplate redisTemplate) {
        this.requestsPerMinute = properties.rateLimit().requestsPerMinute();
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String principal = request.getUserPrincipal() == null ? null : request.getUserPrincipal().getName();
        String key = principal == null ? "ip:" + request.getRemoteAddr() : "user:" + principal;
        long minuteBucket = Instant.now().getEpochSecond() / 60;
        String redisKey = "rate_limit:" + key + ":" + minuteBucket;

        try {
            Long count = redisTemplate.opsForValue().increment(redisKey);
            if (count != null && count == 1L) {
                redisTemplate.expire(redisKey, Duration.ofMinutes(2));
            }

            if (count != null && count > requestsPerMinute) {
                response.setStatus(429);
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"rate_limit_exceeded\"}");
                return;
            }
        } catch (RuntimeException redisFailure) {
            // Redis is an availability dependency, not an authorization
            // dependency. A Redis outage must not turn every request into a
            // 500; the next layer still enforces authentication and input
            // validation.
            log.warn("Rate limiter unavailable; allowing request: {}", redisFailure.getMessage());
        }

        filterChain.doFilter(request, response);
    }
}
