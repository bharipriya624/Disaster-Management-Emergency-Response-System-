package com.relief.disaster.security;

import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.IncorrectClaimException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String VALID_SECRET = "TestJwtSecretKeyForDisasterManagementSystem2026MustBeAtLeast32Bytes";

    @Test
    void generatesAndValidatesClaimsWithExpectedIssuer() {
        JwtService jwtService = new JwtService(VALID_SECRET, 3_600_000L);
        User user = new User();
        user.setId(42L);
        user.setName("Rescue Lead");
        user.setEmail("lead@relief.org");
        user.setRole(Role.RESCUE_LEAD);

        String token = jwtService.generateToken(user);
        Claims claims = jwtService.parseClaims(token);

        assertThat(claims.getIssuer()).isEqualTo(JwtService.ISSUER);
        assertThat(claims.getIssuer()).isEqualTo("disaster-management-api");
        assertThat(claims.getSubject()).isEqualTo("lead@relief.org");
        assertThat(claims.get("userId", Long.class)).isEqualTo(42L);
        assertThat(claims.get("role", String.class)).isEqualTo("RESCUE_LEAD");
        assertThat(claims.get("name", String.class)).isEqualTo("Rescue Lead");
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());

        assertThat(jwtService.extractEmail(token)).isEqualTo("lead@relief.org");
        assertThat(jwtService.isTokenValid(token, "LEAD@relief.org")).isTrue();
        assertThat(jwtService.isTokenValid(token, "other@relief.org")).isFalse();
        assertThat(jwtService.isClaimsValid(null, "lead@relief.org")).isFalse();
    }

    @Test
    void rejectsShortBlankOrInvalidConfigurationSecretsAndExpiration() {
        assertThatThrownBy(() -> new JwtService(null, 60_000L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");

        assertThatThrownBy(() -> new JwtService("   ", 60_000L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("blank");

        assertThatThrownBy(() -> new JwtService("1234567890123456789012345678901", 60_000L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("32 UTF-8 bytes");

        assertThatThrownBy(() -> new JwtService(VALID_SECRET, 0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");

        // Exactly 32 bytes succeeds
        JwtService minValid = new JwtService("12345678901234567890123456789012", 60_000L);
        assertThat(minValid.getExpirationMs()).isEqualTo(60_000L);
    }

    @Test
    void rejectsMalformedTamperedWrongIssuerAndExpiredTokens() {
        JwtService jwtService = new JwtService(VALID_SECRET, 60_000L);
        SecretKey key = Keys.hmacShaKeyFor(VALID_SECRET.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> jwtService.parseClaims("not.a.valid.jwt"))
                .isInstanceOf(JwtException.class);

        SecretKey otherKey = Keys.hmacShaKeyFor(
                "AnotherCompletelyDifferent32ByteSecretKeyForSigning!".getBytes(StandardCharsets.UTF_8)
        );
        String wrongSignatureToken = Jwts.builder()
                .issuer(JwtService.ISSUER)
                .subject("lead@relief.org")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(otherKey)
                .compact();
        assertThatThrownBy(() -> jwtService.parseClaims(wrongSignatureToken))
                .isInstanceOf(JwtException.class);

        String wrongIssuerToken = Jwts.builder()
                .issuer("wrong-issuer")
                .subject("lead@relief.org")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(key)
                .compact();
        assertThatThrownBy(() -> jwtService.parseClaims(wrongIssuerToken))
                .isInstanceOf(IncorrectClaimException.class);

        Date past = new Date(System.currentTimeMillis() - 10_000L);
        String expiredToken = Jwts.builder()
                .issuer(JwtService.ISSUER)
                .subject("lead@relief.org")
                .issuedAt(new Date(System.currentTimeMillis() - 20_000L))
                .expiration(past)
                .signWith(key)
                .compact();
        assertThatThrownBy(() -> jwtService.parseClaims(expiredToken))
                .isInstanceOf(ExpiredJwtException.class);
        assertThatThrownBy(() -> jwtService.isTokenValid(expiredToken, "lead@relief.org"))
                .isInstanceOf(ExpiredJwtException.class);
    }
}
