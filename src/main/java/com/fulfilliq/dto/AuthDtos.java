package com.fulfilliq.dto;

import com.fulfilliq.entity.AccountStatus;
import com.fulfilliq.entity.Role;
import com.fulfilliq.entity.User;
import com.fulfilliq.entity.Warehouse;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class AuthDtos {

    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank(message = "Email is required") @Email String email,
            @NotBlank(message = "Password is required") String password
    ) {}

    public record GoogleLoginRequest(
            @NotBlank(message = "Google ID token is required") String idToken
    ) {}

    public record AuthProvidersResponse(
            boolean googleEnabled,
            String googleClientId,
            boolean smtpConfigured,
            boolean livePaymentGatewayConfigured,
            boolean liveCarrierTrackingConfigured
    ) {}

    public record RegisterRequest(
            @NotBlank(message = "Full name is required") @Size(max = 120) String fullName,
            @NotBlank(message = "Email is required") @Email @Size(max = 150) String email,
            @NotBlank(message = "Password is required") @Size(min = 8, max = 100, message = "Password must be at least 8 characters") String password,
            @Size(max = 40) String phone,
            Role requestedRole,
            @Size(max = 120) String businessUnit,
            @Size(max = 32) String requestedWarehouseCode
    ) {
        public RegisterRequest(String fullName, String email, String password, String phone, Role requestedRole) {
            this(fullName, email, password, phone, requestedRole, null, null);
        }
    }

    public record RegistrationWarehouseOption(String code, String name, String city) {}

    public record AuthResponse(
            String accessToken,
            long expiresInMinutes,
            UserResponse user,
            String message
    ) {}

    public record UserResponse(
            Long id,
            String email,
            String fullName,
            String phone,
            Role role,
            AccountStatus status,
            String authProvider,
            String businessUnit,
            String requestedWarehouseCode,
            List<AssignedWarehouseDto> assignedWarehouses,
            Instant createdAt,
            Instant lastLoginAt
    ) {
        public static UserResponse from(User user) {
            List<AssignedWarehouseDto> whs = user.getAssignedWarehouses().stream()
                    .map(w -> new AssignedWarehouseDto(w.getId(), w.getCode(), w.getName(), w.getCity()))
                    .sorted((a, b) -> a.code().compareToIgnoreCase(b.code()))
                    .toList();
            return new UserResponse(
                    user.getId(),
                    user.getEmail(),
                    user.getFullName(),
                    user.getPhone(),
                    user.getRole(),
                    user.getStatus(),
                    user.getAuthProvider() != null ? user.getAuthProvider() : "LOCAL",
                    user.getBusinessUnit(),
                    user.getRequestedWarehouseCode(),
                    whs,
                    user.getCreatedAt(),
                    user.getLastLoginAt()
            );
        }
    }

    public record AssignedWarehouseDto(Long id, String code, String name, String city) {
        public static AssignedWarehouseDto from(Warehouse w) {
            return new AssignedWarehouseDto(w.getId(), w.getCode(), w.getName(), w.getCity());
        }
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required") @Size(max = 120) String fullName,
            @Size(max = 40) String phone
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required") String currentPassword,
            @NotBlank(message = "New password is required") @Size(min = 8, max = 100, message = "New password must be at least 8 characters") String newPassword
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required") @Email String email
    ) {}

    public record ForgotPasswordResponse(
            String message,
            String resetToken
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required") String token,
            @NotBlank(message = "New password is required") @Size(min = 8, max = 100) String newPassword
    ) {}

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(max = 120) String fullName,
            @Size(max = 40) String phone,
            @NotNull Role role,
            Set<Long> warehouseIds
    ) {}

    public record UpdateUserStatusRequest(@NotNull AccountStatus status) {}

    public record RejectUserRequest(@Size(max = 300) String reason) {}

    public record ApproveUserRequest(Set<Long> warehouseIds) {}

    public record UpdateUserRoleRequest(@NotNull Role role) {}

    public record UpdateUserWarehousesRequest(@NotNull Set<Long> warehouseIds) {}

    public record AdminUserSummaryResponse(
            long totalUsers,
            long activeUsers,
            long pendingApprovals,
            long rejectedUsers,
            long suspendedUsers,
            long deactivatedUsers,
            long managersAndStaff,
            long customers,
            long superAdmins
    ) {}

    public record AdminUserDetailResponse(
            UserResponse user,
            List<com.fulfilliq.entity.AuditLog> activity,
            List<OrderResponse> orders
    ) {}
}
