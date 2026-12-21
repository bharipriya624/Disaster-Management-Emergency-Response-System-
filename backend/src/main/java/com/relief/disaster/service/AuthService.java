package com.relief.disaster.service;

import com.relief.disaster.dto.auth.AuthDtos.AuthResponse;
import com.relief.disaster.dto.auth.AuthDtos.LoginRequest;
import com.relief.disaster.dto.auth.AuthDtos.RegisterRequest;
import com.relief.disaster.dto.auth.AuthDtos.UserSummary;
import com.relief.disaster.entity.User;
import com.relief.disaster.exception.DuplicateResourceException;
import com.relief.disaster.exception.ResourceNotFoundException;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.security.JwtService;
import com.relief.disaster.service.audit.AuditLogService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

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
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateResourceException("An account with email '" + normalizedEmail + "' already exists");
        }

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());

        User saved = userRepository.save(user);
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
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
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
