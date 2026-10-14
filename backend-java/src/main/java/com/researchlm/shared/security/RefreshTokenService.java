package com.researchlm.shared.security;

import com.researchlm.auth.infrastructure.persistence.RefreshTokenEntity;
import com.researchlm.auth.infrastructure.persistence.RefreshTokenRepository;
import com.researchlm.shared.config.SecurityProperties;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final SecurityProperties properties;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, SecurityProperties properties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.properties = properties;
    }

    public String issue(UUID userId, String userAgent, String ipAddress) {
        String rawToken = generateSecureToken();
        String tokenHash = hash(rawToken);

        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setUserId(userId);
        entity.setTokenHash(tokenHash);
        entity.setExpiresAt(OffsetDateTime.now().plusDays(properties.refresh().refreshTokenDays()));
        entity.setUserAgent(userAgent);
        entity.setIpAddress(ipAddress);
        refreshTokenRepository.save(entity);

        return rawToken;
    }

    public UUID validateAndGetUserId(String rawToken) {
        String hash = hash(rawToken);
        RefreshTokenEntity entity = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        if (entity.getRevokedAt() != null) {
            throw new IllegalArgumentException("Refresh token revoked");
        }
        if (!entity.getExpiresAt().isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException("Refresh token expired");
        }

        return entity.getUserId();
    }

    /** Atomically consumes a refresh token so concurrent refresh requests cannot both rotate it. */
    public UUID consume(String rawToken) {
        String hash = hash(rawToken);
        RefreshTokenEntity entity = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));
        OffsetDateTime now = OffsetDateTime.now();
        if (entity.getRevokedAt() != null || !entity.getExpiresAt().isAfter(now)) {
            throw new IllegalArgumentException("Refresh token is invalid or expired");
        }
        if (refreshTokenRepository.revokeIfActive(hash, now) != 1) {
            throw new IllegalArgumentException("Refresh token has already been used");
        }
        return entity.getUserId();
    }

    public void revoke(String rawToken) {
        String hash = hash(rawToken);
        refreshTokenRepository.revokeIfActive(hash, OffsetDateTime.now());
    }

    private String generateSecureToken() {
        byte[] bytes = new byte[64];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to hash token", e);
        }
    }
}
