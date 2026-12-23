package com.fulfilliq.service;

import com.fulfilliq.dto.AuthDtos.AdminUserDetailResponse;
import com.fulfilliq.dto.AuthDtos.UserResponse;
import com.fulfilliq.entity.*;
import com.fulfilliq.repository.AuditLogRepository;
import com.fulfilliq.repository.OrderRepository;
import com.fulfilliq.repository.UserRepository;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserManagementServiceTest {

    private UserRepository userRepository;
    private WarehouseRepository warehouseRepository;
    private AuditLogRepository auditLogRepository;
    private OrderRepository orderRepository;
    private AuditService auditService;
    private NotificationService notificationService;
    private AccessGuard accessGuard;
    private UserManagementService service;

    private User superAdmin;
    private User otherAdmin;
    private User pendingStaff;
    private User opsManager;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        warehouseRepository = mock(WarehouseRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        orderRepository = mock(OrderRepository.class);
        auditService = mock(AuditService.class);
        notificationService = mock(NotificationService.class);
        accessGuard = mock(AccessGuard.class);

        service = new UserManagementService(
                userRepository, warehouseRepository, auditLogRepository, orderRepository,
                new BCryptPasswordEncoder(4), auditService, notificationService, accessGuard
        );

        superAdmin = new User("root@fulfilliq.test", "$2a$04$hash", "Root Admin", null, Role.SUPER_ADMIN, AccountStatus.ACTIVE);
        superAdmin.setId(1L);

        otherAdmin = new User("second@fulfilliq.test", "$2a$04$hash", "Second Admin", null, Role.SUPER_ADMIN, AccountStatus.ACTIVE);
        otherAdmin.setId(2L);

        pendingStaff = new User("staff@fulfilliq.test", "$2a$04$hash", "Pending Staff", null, Role.FULFILMENT_OPERATOR, AccountStatus.PENDING_APPROVAL);
        pendingStaff.setId(3L);

        opsManager = new User("ops@fulfilliq.test", "$2a$04$hash", "Ops Manager", null, Role.OPERATIONS_MANAGER, AccountStatus.ACTIVE);
        opsManager.setId(4L);

        when(accessGuard.requireUser()).thenReturn(new UserPrincipal(superAdmin));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Prevents non-SUPER_ADMIN from calling privileged user management")
    void blocksNonSuperAdminActor() {
        when(accessGuard.requireUser()).thenReturn(new UserPrincipal(opsManager));
        assertThrows(AccessDeniedException.class, () -> service.approveUser(3L));
        verify(auditService).record(eq("ADMIN_ACTION_DENIED"), eq("USER"), isNull(), contains("DENIED"));
    }

    @Test
    @DisplayName("Prevents self-demotion and self-suspension")
    void preventsSelfModification() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(superAdmin));
        assertThrows(IllegalArgumentException.class, () -> service.updateStatus(1L, AccountStatus.SUSPENDED));
        assertThrows(IllegalArgumentException.class, () -> service.updateRole(1L, Role.OPERATIONS_MANAGER));
    }

    @Test
    @DisplayName("Protects the last active SUPER_ADMIN from demotion or suspension")
    void protectsLastActiveSuperAdmin() {
        when(accessGuard.requireUser()).thenReturn(new UserPrincipal(otherAdmin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(superAdmin));
        when(userRepository.countByRoleAndStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE)).thenReturn(1L);

        assertThrows(IllegalArgumentException.class, () -> service.updateStatus(1L, AccountStatus.DEACTIVATED));
        assertThrows(IllegalArgumentException.class, () -> service.updateRole(1L, Role.ANALYST));
        verify(auditService, times(2)).record(eq("SUPER_ADMIN_PROTECTED"), eq("USER"), eq(1L), contains("DENIED"));
    }

    @Test
    @DisplayName("Approves and rejects staff registration requests with audit records")
    void approvesAndRejectsStaffRequests() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(pendingStaff));

        UserResponse approved = service.approveUser(3L);
        assertEquals(AccountStatus.ACTIVE, approved.status());
        verify(notificationService).notifyUser(eq(3L), eq(NotificationType.ACCOUNT_APPROVAL), anyString(), anyString(), eq("USER"), eq(3L));
        verify(auditService).record(eq("USER_APPROVED"), eq("USER"), eq(3L), contains("SUCCESS"));

        pendingStaff.setStatus(AccountStatus.PENDING_APPROVAL);
        UserResponse rejected = service.rejectUser(3L, "Missing warehouse ID");
        assertEquals(AccountStatus.REJECTED, rejected.status());
        verify(auditService).record(eq("USER_REJECTED"), eq("USER"), eq(3L), contains("Missing warehouse ID"));
    }

    @Test
    @DisplayName("Returns safe user detail without exposing authentication secrets")
    void returnsSafeUserDetail() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(pendingStaff));
        when(auditLogRepository.findUserActivity(3L, "3")).thenReturn(List.of());
        when(orderRepository.findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc("staff@fulfilliq.test")).thenReturn(List.of());

        AdminUserDetailResponse detail = service.getUserDetail(3L);
        assertEquals("staff@fulfilliq.test", detail.user().email());
        assertEquals("LOCAL", detail.user().authProvider());
        assertNotNull(detail.activity());
        assertNotNull(detail.orders());
    }
}
