package com.fulfilliq.service;

import com.fulfilliq.dto.AuthDtos.*;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.DuplicateResourceException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.PasswordResetTokenRepository;
import com.fulfilliq.repository.UserRepository;
import com.fulfilliq.security.JwtService;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final EmailNotificationService emailNotificationService;
    private final boolean exposeResetToken;

    public AuthService(UserRepository userRepository,
                       PasswordResetTokenRepository tokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditService auditService,
                       NotificationService notificationService,
                       EmailNotificationService emailNotificationService,
                       @Value("${fulfilliq.security.expose-reset-token-in-response:false}") boolean exposeResetToken) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.emailNotificationService = emailNotificationService;
        this.exposeResetToken = exposeResetToken;
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new BadCredentialsException("Invalid email address or password."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email address or password.");
        }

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

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        UserPrincipal principal = new UserPrincipal(user);
        String token = jwtService.generateToken(principal);
        auditService.recordWithActor(user.getId(), user.getEmail(), user.getRole().name(),
                "AUTH_LOGIN", "USER", user.getId(), "Signed in successfully.");

        return new AuthResponse(token, jwtService.getExpirationMinutes(), UserResponse.from(user), "Signed in successfully.");
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("An account with this email address already exists.");
        }

        Role requested = request.requestedRole() != null ? request.requestedRole() : Role.CUSTOMER;
        // Staff self-registrations require administrator approval; never allow self-registering as SUPER_ADMIN
        if (requested == Role.SUPER_ADMIN) {
            throw new IllegalArgumentException("Administrator accounts cannot be self-registered.");
        }

        boolean isCustomer = requested == Role.CUSTOMER;
        AccountStatus initialStatus = isCustomer ? AccountStatus.ACTIVE : AccountStatus.PENDING_APPROVAL;

        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null,
                requested,
                initialStatus
        );
        if (!isCustomer) {
            if (request.businessUnit() != null && !request.businessUnit().isBlank()) {
                user.setBusinessUnit(request.businessUnit().trim());
            }
            if (request.requestedWarehouseCode() != null && !request.requestedWarehouseCode().isBlank()) {
                user.setRequestedWarehouseCode(request.requestedWarehouseCode().trim().toUpperCase());
            }
        }
        user = userRepository.save(user);

        String hubNote = (!isCustomer && user.getRequestedWarehouseCode() != null)
                ? " Requested warehouse: " + user.getRequestedWarehouseCode() + "."
                : "";
        auditService.recordWithActor(user.getId(), user.getEmail(), user.getRole().name(),
                "AUTH_REGISTER", "USER", user.getId(),
                "Registered account with role " + requested.name() + " and status " + initialStatus.name() + "." + hubNote);

        if (!isCustomer) {
            notificationService.notifyRole(
                    Role.SUPER_ADMIN,
                    NotificationType.ACCOUNT_APPROVAL,
                    "Staff account awaiting approval",
                    user.getFullName() + " (" + user.getEmail() + ") requested " + requested.name() + " access." + hubNote,
                    "USER",
                    user.getId()
            );
            return new AuthResponse(null, 0, UserResponse.from(user),
                    "Your staff account request has been submitted and is awaiting administrator approval.");
        }

        UserPrincipal principal = new UserPrincipal(user);
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, jwtService.getExpirationMinutes(), UserResponse.from(user),
                "Account created and signed in.");
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null);
        user = userRepository.save(user);
        auditService.record("PROFILE_UPDATED", "USER", user.getId(), "Updated profile details.");
        return UserResponse.from(user);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Your current password is incorrect.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        auditService.record("PASSWORD_CHANGED", "USER", user.getId(), "Password updated by account owner.");
    }

    @Transactional
    public ForgotPasswordResponse requestPasswordReset(ForgotPasswordRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim()).orElse(null);
        if (user == null) {
            return new ForgotPasswordResponse(
                    "If an account exists for that email address, reset instructions have been prepared.", null);
        }
        String rawToken = UUID.randomUUID().toString().replace("-", "");
        PasswordResetToken reset = new PasswordResetToken(user, rawToken, Instant.now().plus(30, ChronoUnit.MINUTES));
        tokenRepository.save(reset);

        auditService.recordWithActor(user.getId(), user.getEmail(), user.getRole().name(),
                "PASSWORD_RESET_REQUESTED", "USER", user.getId(), "Issued one-time password reset token.");

        emailNotificationService.send(
                user.getEmail(),
                "FulfillIQ Password Reset Code",
                "Use this one-time code within 30 minutes to reset your password: " + rawToken,
                "PASSWORD_RESET"
        );

        String message = emailNotificationService.isConfigured()
                ? "Password reset instructions have been sent to your email address (valid for 30 minutes)."
                : "Password reset code generated (valid for 30 minutes). Email delivery is awaiting SMTP configuration.";

        return new ForgotPasswordResponse(
                message,
                exposeResetToken ? rawToken : null
        );
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken reset = tokenRepository.findByToken(request.token().trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired password reset token."));
        if (reset.isUsed() || reset.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("This password reset token has already been used or has expired.");
        }
        User user = reset.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        reset.setUsed(true);
        tokenRepository.save(reset);

        auditService.recordWithActor(user.getId(), user.getEmail(), user.getRole().name(),
                "PASSWORD_RESET_COMPLETED", "USER", user.getId(), "Password was reset using one-time token.");
    }
}
