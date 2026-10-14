package com.researchlm.auth.application;

import com.researchlm.auth.api.AuthDtos;
import com.researchlm.auth.domain.Role;
import com.researchlm.auth.infrastructure.persistence.UserEntity;
import com.researchlm.auth.infrastructure.persistence.UserRepository;
import com.researchlm.shared.exception.BadRequestException;
import com.researchlm.shared.exception.NotFoundException;
import com.researchlm.shared.exception.UnauthorizedException;
import com.researchlm.shared.security.JwtService;
import com.researchlm.shared.security.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request, HttpServletRequest httpRequest) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailAndDeletedAtIsNull(email)) {
            throw new BadRequestException("Email already in use");
        }

        UserEntity user = new UserEntity();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setDisplayName(request.displayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.USER);
        user.setActive(true);

        userRepository.save(user);

        return issueTokens(user, httpRequest);
    }

    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request, HttpServletRequest httpRequest) {
        UserEntity user = userRepository.findByEmailAndDeletedAtIsNull(normalizeEmail(request.email()))
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (!user.isActive() || user.getDeletedAt() != null) {
            throw new UnauthorizedException("User is inactive");
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials");
        }

        user.setLastLoginAt(OffsetDateTime.now());
        userRepository.save(user);

        return issueTokens(user, httpRequest);
    }

    @Transactional
    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshRequest request, HttpServletRequest httpRequest) {
        UUID userId = refreshTokenService.consume(request.refreshToken());

        UserEntity user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        if (!user.isActive() || user.getDeletedAt() != null) {
            throw new UnauthorizedException("User is inactive");
        }

        return issueTokens(user, httpRequest);
    }

    @Transactional
    public void logout(AuthDtos.RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> me(UUID userId) {
        UserEntity user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
        if (!user.isActive()) {
            throw new NotFoundException("User not found");
        }

        return Map.of(
                "id", user.getId(),
                "email", user.getEmail(),
                "displayName", user.getDisplayName(),
                "role", user.getRole().name()
        );
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private AuthDtos.AuthResponse issueTokens(UserEntity user, HttpServletRequest httpRequest) {
        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        String refreshToken = refreshTokenService.issue(
                user.getId(),
                httpRequest.getHeader("User-Agent"),
                httpRequest.getRemoteAddr()
        );

        return new AuthDtos.AuthResponse(
                accessToken,
                refreshToken,
                "Bearer",
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole().name()
        );
    }
}
