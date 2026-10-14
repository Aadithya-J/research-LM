package com.researchlm.auth.application;

import com.researchlm.auth.api.AuthDtos;
import com.researchlm.auth.infrastructure.persistence.UserRepository;
import com.researchlm.shared.exception.BadRequestException;
import com.researchlm.shared.security.JwtService;
import com.researchlm.shared.security.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private HttpServletRequest request;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerShouldFailWhenEmailAlreadyExists() {
        var command = new AuthDtos.RegisterRequest("test@example.com", "StrongPass#123", "Test User");
        when(userRepository.existsByEmailAndDeletedAtIsNull("test@example.com")).thenReturn(true);

        assertThrows(BadRequestException.class, () -> authService.register(command, request));
    }
}
