package com.fulfilliq.controller;

import com.fulfilliq.dto.AuthDtos.*;
import com.fulfilliq.integration.CarrierTrackingPort;
import com.fulfilliq.integration.PaymentGatewayPort;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.security.UserPrincipal;
import com.fulfilliq.service.AuthService;
import com.fulfilliq.service.EmailNotificationService;
import com.fulfilliq.service.GoogleOAuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final GoogleOAuthService googleOAuthService;
    private final EmailNotificationService emailNotificationService;
    private final PaymentGatewayPort paymentGatewayPort;
    private final CarrierTrackingPort carrierTrackingPort;
    private final WarehouseRepository warehouseRepository;

    public AuthController(AuthService authService,
                          GoogleOAuthService googleOAuthService,
                          EmailNotificationService emailNotificationService,
                          PaymentGatewayPort paymentGatewayPort,
                          CarrierTrackingPort carrierTrackingPort,
                          WarehouseRepository warehouseRepository) {
        this.authService = authService;
        this.googleOAuthService = googleOAuthService;
        this.emailNotificationService = emailNotificationService;
        this.paymentGatewayPort = paymentGatewayPort;
        this.carrierTrackingPort = carrierTrackingPort;
        this.warehouseRepository = warehouseRepository;
    }

    @GetMapping("/registration-options")
    public ResponseEntity<List<RegistrationWarehouseOption>> registrationOptions() {
        List<RegistrationWarehouseOption> options = warehouseRepository.findByActiveTrueOrderByCodeAsc().stream()
                .map(w -> new RegistrationWarehouseOption(w.getCode(), w.getName(), w.getCity()))
                .toList();
        return ResponseEntity.ok(options);
    }

    @GetMapping("/providers")
    public ResponseEntity<AuthProvidersResponse> providers() {
        boolean googleConfigured = googleOAuthService.isConfigured();
        return ResponseEntity.ok(new AuthProvidersResponse(
                googleConfigured,
                googleConfigured ? googleOAuthService.getClientIdForConfigCheck() : null,
                emailNotificationService.isConfigured(),
                paymentGatewayPort.isLiveGatewayConfigured(),
                carrierTrackingPort.isLiveTrackingConfigured()
        ));
    }

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        return ResponseEntity.ok(googleOAuthService.authenticateWithGoogle(request.idToken()));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(authService.getProfile(principal.getId()));
    }

    @PutMapping("/profile")
    public ResponseEntity<UserResponse> updateProfile(@AuthenticationPrincipal UserPrincipal principal,
                                                      @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(authService.updateProfile(principal.getId(), request));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                                              @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal.getId(), request);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.requestPasswordReset(request));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You may now sign in."));
    }
}
