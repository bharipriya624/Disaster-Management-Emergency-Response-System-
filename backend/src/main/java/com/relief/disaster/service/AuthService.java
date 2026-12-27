package com.relief.disaster.service;

import com.relief.disaster.dto.auth.AuthDtos.AuthResponse;
import com.relief.disaster.dto.auth.AuthDtos.CreateUserRequest;
import com.relief.disaster.dto.auth.AuthDtos.LoginRequest;
import com.relief.disaster.dto.auth.AuthDtos.RegisterRequest;
import com.relief.disaster.dto.auth.AuthDtos.UserSummary;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.exception.BusinessRuleException;
import com.relief.disaster.exception.DuplicateResourceException;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.JwtService;
import com.relief.disaster.service.audit.AuditLogService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            AuditLogService auditLogService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        Role requestedRole = request.role() != null ? request.role() : Role.CITIZEN;
        if (requestedRole != Role.CITIZEN) {
            throw new AccessDeniedException("Public registration is restricted to CITIZEN accounts");
        }

        User saved = createAndSaveUser(request.name(), request.email(), request.password(), Role.CITIZEN);
        auditLogService.record(
                saved.getEmail(),
                saved.getRole().name(),
                "USER_REGISTERED",
                "User",
                saved.getId(),
                "Registered new user with role " + saved.getRole()
        );

        String token = jwtService.generateToken(saved);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toSummary(saved));
    }

    @Transactional
    public UserSummary createUser(CreateUserRequest request) {
        User saved = createAndSaveUser(request.name(), request.email(), request.password(), request.role());
        auditLogService.recordCurrentActor(
                "USER_PROVISIONED",
                "User",
                saved.getId(),
                "Provisioned user %s with role %s".formatted(saved.getEmail(), saved.getRole())
        );
        return toSummary(saved);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        validatePasswordBytes(request.password());
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + normalizedEmail));

        auditLogService.record(
                user.getEmail(),
                user.getRole().name(),
                "USER_LOGIN",
                "User",
                user.getId(),
                "User authenticated successfully"
        );

        String token = jwtService.generateToken(user);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMs(), toSummary(user));
    }

    @Transactional(readOnly = true)
    public UserSummary getProfileByEmail(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + email));
        return toSummary(user);
    }

    private User createAndSaveUser(String name, String email, String rawPassword, Role role) {
        validatePasswordBytes(rawPassword);
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with email '" + normalizedEmail + "' already exists");
        }

        User user = new User();
        user.setName(name.trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        return userRepository.save(user);
    }

    private void validatePasswordBytes(String password) {
        if (password != null && password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new BusinessRuleException("Password must not exceed " + BCRYPT_MAX_PASSWORD_BYTES + " UTF-8 bytes");
        }
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getCreatedAt()
        );
    }
}
