package com.researchlm.shared.security.support;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CurrentUser {

    public UUID id(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof UUID uuid) {
            return uuid;
        }
        if (principal instanceof String s) {
            return UUID.fromString(s);
        }
        throw new IllegalStateException("Unsupported authentication principal type");
    }
}
