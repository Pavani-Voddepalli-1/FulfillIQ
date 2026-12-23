package com.fulfilliq.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final int MIN_SECRET_LENGTH = 32;

    private final SecretKey secretKey;
    private final long expirationMinutes;

    public JwtService(
            @Value("${fulfilliq.security.jwt-secret:}") String configuredSecret,
            @Value("${fulfilliq.security.jwt-expiration-minutes:720}") long expirationMinutes,
            Environment environment) {
        this.expirationMinutes = expirationMinutes;
        boolean isProd = environment != null
                && Arrays.asList(environment.getActiveProfiles()).contains("prod");

        String trimmed = configuredSecret != null ? configuredSecret.trim() : "";
        if (trimmed.length() >= MIN_SECRET_LENGTH) {
            this.secretKey = Keys.hmacShaKeyFor(trimmed.getBytes(StandardCharsets.UTF_8));
        } else if (isProd) {
            throw new IllegalStateException(
                    "JWT_SECRET must be configured with at least " + MIN_SECRET_LENGTH
                            + " characters when running with the 'prod' profile.");
        } else {
            // Generates a cryptographically strong ephemeral secret when JWT_SECRET is omitted (dev/test only).
            byte[] randomBytes = new byte[48];
            new SecureRandom().nextBytes(randomBytes);
            this.secretKey = Keys.hmacShaKeyFor(randomBytes);
            log.warn("JWT_SECRET is not set or shorter than {} characters. Generated an ephemeral signing key for this session.",
                    MIN_SECRET_LENGTH);
        }
    }

    public String generateToken(UserPrincipal principal) {
        Instant now = Instant.now();
        Instant expiry = now.plus(expirationMinutes, ChronoUnit.MINUTES);

        return Jwts.builder()
                .subject(principal.getEmail())
                .claim("uid", principal.getId())
                .claim("role", principal.getRole().name())
                .claim("name", principal.getFullName())
                .claim("whIds", List.copyOf(principal.getAssignedWarehouseIds()))
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(secretKey)
                .compact();
    }

    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public boolean isValid(String token) {
        try {
            Claims claims = parseClaims(token);
            return claims.getExpiration().after(new Date());
        } catch (Exception ex) {
            return false;
        }
    }

    public long getExpirationMinutes() {
        return expirationMinutes;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
