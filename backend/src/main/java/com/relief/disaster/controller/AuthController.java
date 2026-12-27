package com.relief.disaster.controller;

import com.relief.disaster.dto.auth.AuthDtos.AuthResponse;
import com.relief.disaster.dto.auth.AuthDtos.CreateUserRequest;
import com.relief.disaster.dto.auth.AuthDtos.LoginRequest;
import com.relief.disaster.dto.auth.AuthDtos.RegisterRequest;
import com.relief.disaster.dto.auth.AuthDtos.UserSummary;
import com.relief.disaster.security.AppUserPrincipal;
import com.relief.disaster.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "User registration, role provisioning, JWT login, and profile endpoints")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @SecurityRequirements()
    @Operation(summary = "Register a new citizen user account and issue a JWT token")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @SecurityRequirements()
    @Operation(summary = "Authenticate credentials and issue a JWT token")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('AUTHORITY')")
    @Operation(summary = "Provision an operational user account with an assigned role (AUTHORITY only)")
    public ResponseEntity<UserSummary> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.createUser(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user profile")
    public ResponseEntity<UserSummary> me(@AuthenticationPrincipal AppUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationCredentialsNotFoundException("Authenticated user principal is required");
        }
        return ResponseEntity.ok(authService.getProfileByEmail(principal.getEmail()));
    }
}
