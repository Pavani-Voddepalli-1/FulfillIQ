package com.fulfilliq.service;

import com.fulfilliq.dto.AuthDtos.AuthResponse;
import com.fulfilliq.dto.AuthDtos.UserResponse;
import com.fulfilliq.entity.AccountStatus;
import com.fulfilliq.entity.Role;
import com.fulfilliq.entity.User;
import com.fulfilliq.repository.UserRepository;
import com.fulfilliq.security.JwtService;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Validates Google OAuth 2.0 ID tokens server-side against Google's tokeninfo endpoint.
 * Never grants administrative/staff roles automatically: newly created Google accounts
 * always receive Role.CUSTOMER. Existing accounts link safely without changing role.
 */
@Service
public class GoogleOAuthService {

    private final String googleClientId;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final RestClient restClient;

    public GoogleOAuthService(
            @Value("${fulfilliq.security.google-client-id:}") String googleClientId,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuditService auditService) {
        this.googleClientId = googleClientId != null ? googleClientId.trim() : "";
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.restClient = RestClient.create();
    }

    public boolean isConfigured() {
        return !googleClientId.isEmpty();
    }

    public String getClientIdForConfigCheck() {
        return googleClientId;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public AuthResponse authenticateWithGoogle(String idToken) {
        if (!isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Google sign-in is not configured on this server yet. Please use email and password sign-in.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("Google ID token is required.");
        }

        Map<String, Object> tokenInfo;
        try {
            tokenInfo = restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", idToken.trim())
                    .retrieve()
                    .body(Map.class);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google token validation failed.");
        }

        if (tokenInfo == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google authentication token.");
        }

        String audience = String.valueOf(tokenInfo.getOrDefault("aud", ""));
        if (!googleClientId.equals(audience)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google token audience mismatch.");
        }

        boolean emailVerified = "true".equalsIgnoreCase(String.valueOf(tokenInfo.getOrDefault("email_verified", "false")));
        String email = String.valueOf(tokenInfo.getOrDefault("email", "")).trim().toLowerCase();
        String sub = String.valueOf(tokenInfo.getOrDefault("sub", "")).trim();
        String name = String.valueOf(tokenInfo.getOrDefault("name", email)).trim();

        if (!emailVerified || email.isEmpty() || sub.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account email must be verified.");
        }

        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            // New Google sign-ins ALWAYS receive the lowest-privilege CUSTOMER role
            user = new User(
                    email,
                    passwordEncoder.encode(UUID.randomUUID().toString()),
                    name.isEmpty() ? email : name,
                    null,
                    Role.CUSTOMER,
                    AccountStatus.ACTIVE
            );
            user.setAuthProvider("GOOGLE");
            user.setProviderSubject(sub);
            user = userRepository.save(user);
            auditService.recordWithActor(user.getId(), user.getEmail(), user.getRole().name(),
                    "AUTH_GOOGLE_REGISTER", "USER", user.getId(),
                    "Registered CUSTOMER account via verified Google sign-in.");
        } else {
            if (user.getStatus() == AccountStatus.PENDING_APPROVAL) {
                throw new DisabledException("Your staff account request is awaiting administrator approval.");
            }
            if (user.getStatus() == AccountStatus.REJECTED) {
                throw new DisabledException("Your staff account request was rejected by an administrator.");
            }
            if (user.getStatus() == AccountStatus.SUSPENDED) {
                throw new LockedException("Your account has been suspended. Please contact your administrator.");
            }
            if (user.getStatus() == AccountStatus.DEACTIVATED) {
                throw new DisabledException("Your account has been deactivated.");
            }
            // Reject conflicting Google subject linked to same email
            if (user.getProviderSubject() != null && !user.getProviderSubject().equals(sub)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This email is already linked to a different external identity.");
            }
            if (user.getProviderSubject() == null) {
                user.setProviderSubject(sub);
            }
        }

        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        UserPrincipal principal = new UserPrincipal(user);
        String jwt = jwtService.generateToken(principal);
        auditService.recordWithActor(user.getId(), user.getEmail(), user.getRole().name(),
                "AUTH_GOOGLE_LOGIN", "USER", user.getId(), "Signed in via verified Google account.");

        return new AuthResponse(jwt, jwtService.getExpirationMinutes(), UserResponse.from(user),
                "Signed in with Google.");
    }
}
