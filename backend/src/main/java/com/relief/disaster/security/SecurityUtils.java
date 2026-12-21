package com.relief.disaster.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<AppUserPrincipal> currentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserPrincipal principal) {
            return Optional.of(principal);
        }
        return Optional.empty();
    }

    public static String currentActorEmail() {
        return currentPrincipal().map(AppUserPrincipal::getEmail).orElse("SYSTEM");
    }

    public static String currentActorRole() {
        return currentPrincipal().map(p -> p.getRole().name()).orElse("SYSTEM");
    }
}
