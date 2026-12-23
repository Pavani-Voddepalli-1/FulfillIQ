package com.fulfilliq.service;

import com.fulfilliq.dto.AuthDtos.*;
import com.fulfilliq.dto.OrderResponse;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.DuplicateResourceException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.AuditLogRepository;
import com.fulfilliq.repository.OrderRepository;
import com.fulfilliq.repository.UserRepository;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class UserManagementService {

    private final UserRepository userRepository;
    private final WarehouseRepository warehouseRepository;
    private final AuditLogRepository auditLogRepository;
    private final OrderRepository orderRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final AccessGuard accessGuard;

    public UserManagementService(UserRepository userRepository,
                                 WarehouseRepository warehouseRepository,
                                 AuditLogRepository auditLogRepository,
                                 OrderRepository orderRepository,
                                 PasswordEncoder passwordEncoder,
                                 AuditService auditService,
                                 NotificationService notificationService,
                                 AccessGuard accessGuard) {
        this.userRepository = userRepository;
        this.warehouseRepository = warehouseRepository;
        this.auditLogRepository = auditLogRepository;
        this.orderRepository = orderRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.accessGuard = accessGuard;
    }

    private UserPrincipal requireSuperAdmin() {
        UserPrincipal actor = accessGuard.requireUser();
        if (actor.getRole() != Role.SUPER_ADMIN) {
            auditService.record("ADMIN_ACTION_DENIED", "USER", null,
                    "Outcome: DENIED. Non-Admin attempted privileged user management operation.");
            throw new AccessDeniedException("Only an Admin can perform this administrative action.");
        }
        return actor;
    }

    private void ensureNotLastActiveSuperAdmin(User target, String attemptedAction) {
        if (target.getRole() == Role.SUPER_ADMIN && target.getStatus() == AccountStatus.ACTIVE) {
            long activeAdmins = userRepository.countByRoleAndStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE);
            if (activeAdmins <= 1) {
                auditService.record("SUPER_ADMIN_PROTECTED", "USER", target.getId(),
                        "Outcome: DENIED. Prevented " + attemptedAction + " on the last active Admin (" + target.getEmail() + ").");
                throw new IllegalArgumentException(
                        "Cannot " + attemptedAction + " the last active Admin account.");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers(AccountStatus status, Role role, String search,
                                        LocalDate registeredFrom, LocalDate registeredTo) {
        String q = search != null ? search.trim().toLowerCase() : "";
        Instant fromInstant = registeredFrom != null ? registeredFrom.atStartOfDay(ZoneOffset.UTC).toInstant() : null;
        Instant toInstant = registeredTo != null ? registeredTo.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant() : null;

        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(u -> status == null || u.getStatus() == status)
                .filter(u -> role == null || u.getRole() == role)
                .filter(u -> q.isEmpty()
                        || u.getFullName().toLowerCase().contains(q)
                        || u.getEmail().toLowerCase().contains(q))
                .filter(u -> fromInstant == null || !u.getCreatedAt().isBefore(fromInstant))
                .filter(u -> toInstant == null || u.getCreatedAt().isBefore(toInstant))
                .map(UserResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminUserSummaryResponse getSummary() {
        List<User> all = userRepository.findAll();
        long active = all.stream().filter(u -> u.getStatus() == AccountStatus.ACTIVE).count();
        long pending = all.stream().filter(u -> u.getStatus() == AccountStatus.PENDING_APPROVAL).count();
        long rejected = all.stream().filter(u -> u.getStatus() == AccountStatus.REJECTED).count();
        long suspended = all.stream().filter(u -> u.getStatus() == AccountStatus.SUSPENDED).count();
        long deactivated = all.stream().filter(u -> u.getStatus() == AccountStatus.DEACTIVATED).count();
        long customers = all.stream().filter(u -> u.getRole() == Role.CUSTOMER).count();
        long superAdmins = all.stream().filter(u -> u.getRole() == Role.SUPER_ADMIN).count();
        long managersAndStaff = all.size() - customers - superAdmins;
        return new AdminUserSummaryResponse(
                all.size(), active, pending, rejected, suspended, deactivated,
                managersAndStaff, customers, superAdmins
        );
    }

    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUserDetail(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        List<AuditLog> activity = auditLogRepository.findUserActivity(user.getId(), String.valueOf(user.getId()))
                .stream().limit(50).toList();
        List<OrderResponse> orders = orderRepository
                .findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc(user.getEmail())
                .stream().map(OrderResponse::from).toList();
        return new AdminUserDetailResponse(UserResponse.from(user), activity, orders);
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        requireSuperAdmin();
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("An account with email '" + email + "' already exists.");
        }

        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                request.phone() != null && !request.phone().isBlank() ? request.phone().trim() : null,
                request.role(),
                AccountStatus.ACTIVE
        );

        if (request.warehouseIds() != null && !request.warehouseIds().isEmpty()) {
            Set<Warehouse> warehouses = new HashSet<>(warehouseRepository.findAllById(request.warehouseIds()));
            user.setAssignedWarehouses(warehouses);
        }

        user = userRepository.save(user);
        auditService.record("USER_CREATED", "USER", user.getId(),
                "Outcome: SUCCESS. Created user " + user.getEmail() + " with role " + user.getRole().name() + ".");
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse approveUser(Long userId) {
        return approveUser(userId, null);
    }

    @Transactional
    public UserResponse approveUser(Long userId, Set<Long> warehouseIds) {
        requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        AccountStatus previous = user.getStatus();
        user.setStatus(AccountStatus.ACTIVE);
        if (warehouseIds != null) {
            Set<Warehouse> warehouses = new HashSet<>(warehouseRepository.findAllById(warehouseIds));
            user.setAssignedWarehouses(warehouses);
        }
        user = userRepository.save(user);

        String hubSummary = user.getAssignedWarehouses().stream()
                .map(Warehouse::getCode).sorted().reduce((a, b) -> a + ", " + b).orElse("none");
        auditService.record("USER_APPROVED", "USER", user.getId(),
                "Outcome: SUCCESS. Approved " + user.getEmail() + " (" + previous + " -> ACTIVE, role " + user.getRole() + ", warehouses: " + hubSummary + ").");
        notificationService.notifyUser(user.getId(), NotificationType.ACCOUNT_APPROVAL,
                "Account approved", "Your staff account request has been approved. You may now sign in.",
                "USER", user.getId());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse rejectUser(Long userId, String reason) {
        UserPrincipal actor = requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (actor.getId().equals(user.getId())) {
            throw new IllegalArgumentException("You cannot reject your own account.");
        }
        ensureNotLastActiveSuperAdmin(user, "reject");

        AccountStatus previous = user.getStatus();
        user.setStatus(AccountStatus.REJECTED);
        user = userRepository.save(user);
        String note = (reason != null && !reason.isBlank()) ? reason.trim() : "Request declined by administrator.";

        auditService.record("USER_REJECTED", "USER", user.getId(),
                "Outcome: SUCCESS. Rejected " + user.getEmail() + " (" + previous + " -> REJECTED). Reason: " + note);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateStatus(Long userId, AccountStatus status) {
        UserPrincipal actor = requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (actor.getId().equals(user.getId()) && status != AccountStatus.ACTIVE) {
            auditService.record("USER_STATUS_DENIED", "USER", user.getId(),
                    "Outcome: DENIED. Prevented self status change to " + status + " for " + user.getEmail() + ".");
            throw new IllegalArgumentException("You cannot suspend, deactivate, or reject your own account.");
        }
        if (status != AccountStatus.ACTIVE) {
            ensureNotLastActiveSuperAdmin(user, "change status of");
        }

        AccountStatus previous = user.getStatus();
        user.setStatus(status);
        user = userRepository.save(user);

        auditService.record("USER_STATUS_CHANGED", "USER", user.getId(),
                "Outcome: SUCCESS. Changed status for " + user.getEmail() + " from " + previous + " to " + status + ".");

        if (previous == AccountStatus.PENDING_APPROVAL && status == AccountStatus.ACTIVE) {
            notificationService.notifyUser(user.getId(), NotificationType.ACCOUNT_APPROVAL,
                    "Account approved", "Your staff account is now active. You may access assigned modules.",
                    "USER", user.getId());
        }
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateRole(Long userId, Role role) {
        UserPrincipal actor = requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (actor.getId().equals(user.getId()) && role != user.getRole()) {
            auditService.record("USER_ROLE_DENIED", "USER", user.getId(),
                    "Outcome: DENIED. Prevented self role modification for " + user.getEmail() + ".");
            throw new IllegalArgumentException("You cannot modify your own role or privileges.");
        }
        if (user.getRole() == Role.SUPER_ADMIN && role != Role.SUPER_ADMIN) {
            ensureNotLastActiveSuperAdmin(user, "demote");
        }

        Role previous = user.getRole();
        user.setRole(role);
        user = userRepository.save(user);

        auditService.record("USER_ROLE_CHANGED", "USER", user.getId(),
                "Outcome: SUCCESS. Changed role for " + user.getEmail() + " from " + previous + " to " + role + ".");
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateWarehouses(Long userId, Set<Long> warehouseIds) {
        requireSuperAdmin();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        Set<Warehouse> warehouses = new HashSet<>(warehouseRepository.findAllById(warehouseIds));
        user.setAssignedWarehouses(warehouses);
        user = userRepository.save(user);

        String codes = warehouses.stream().map(Warehouse::getCode).sorted().reduce((a, b) -> a + ", " + b).orElse("none");
        auditService.record("USER_WAREHOUSES_UPDATED", "USER", user.getId(),
                "Outcome: SUCCESS. Assigned warehouses for " + user.getEmail() + ": " + codes + ".");
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listStaffForWarehouse(Long warehouseId) {
        return userRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(u -> u.getAssignedWarehouses().stream().anyMatch(w -> w.getId().equals(warehouseId)))
                .map(UserResponse::from)
                .toList();
    }
}
