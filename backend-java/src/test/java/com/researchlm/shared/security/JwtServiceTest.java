package com.researchlm.shared.security;

import com.researchlm.auth.domain.Role;
import com.researchlm.shared.config.SecurityProperties;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService(
            new SecurityProperties(
                    new SecurityProperties.Jwt("ZGVjaXBoZXItZGV2LWp3dC1zZWNyZXQtZGVjaXBoZXItZGV2LWp3dC1zZWNyZXQ=", 30),
                    new SecurityProperties.Refresh(14),
                    new SecurityProperties.RateLimit(120)
            )
    );

    @Test
    void shouldGenerateAndParseJwt() {
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateAccessToken(userId, "user@example.com", Role.USER);
        Claims claims = jwtService.parseClaims(token);

        assertNotNull(token);
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("user@example.com", claims.get("email", String.class));
        assertEquals("USER", claims.get("role", String.class));
    }
}
