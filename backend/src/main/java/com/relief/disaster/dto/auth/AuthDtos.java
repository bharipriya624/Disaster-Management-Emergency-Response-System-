package com.relief.disaster.dto.auth;

import com.relief.disaster.entity.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 120, message = "Name must be at most 120 characters")
            String name,

            @NotBlank(message = "Email is required")
            @Email(message = "Valid email is required")
            @Size(max = 180, message = "Email must be at most 180 characters")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 72, message = "Password must be between 6 and 72 characters")
            String password,

            Role role
    ) {
    }

    public record CreateUserRequest(
            @NotBlank(message = "Name is required")
            @Size(max = 120, message = "Name must be at most 120 characters")
            String name,

            @NotBlank(message = "Email is required")
            @Email(message = "Valid email is required")
            @Size(max = 180, message = "Email must be at most 180 characters")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 72, message = "Password must be between 6 and 72 characters")
            String password,

            @NotNull(message = "Role is required")
            Role role
    ) {
    }

    public record LoginRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Valid email is required")
            @Size(max = 180, message = "Email must be at most 180 characters")
            String email,

            @NotBlank(message = "Password is required")
            @Size(max = 72, message = "Password must be at most 72 characters")
            String password
    ) {
    }

    public record UserSummary(
            Long id,
            String name,
            String email,
            Role role,
            Instant createdAt
    ) {
    }

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresInMs,
            UserSummary user
    ) {
    }
}
