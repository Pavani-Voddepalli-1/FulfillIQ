package com.fulfilliq.controller;

import com.fulfilliq.dto.AuthDtos.*;
import com.fulfilliq.entity.AccountStatus;
import com.fulfilliq.entity.Role;
import com.fulfilliq.service.UserManagementService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminUserController {

    private final UserManagementService userManagementService;

    public AdminUserController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> listUsers(
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredTo) {
        return ResponseEntity.ok(userManagementService.listUsers(status, role, search, registeredFrom, registeredTo));
    }

    @GetMapping("/summary")
    public ResponseEntity<AdminUserSummaryResponse> getSummary() {
        return ResponseEntity.ok(userManagementService.getSummary());
    }

    @GetMapping("/{id}/detail")
    public ResponseEntity<AdminUserDetailResponse> getUserDetail(@PathVariable Long id) {
        return ResponseEntity.ok(userManagementService.getUserDetail(id));
    }

    @PostMapping
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userManagementService.createUser(request));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<UserResponse> approveUser(@PathVariable Long id,
                                                    @RequestBody(required = false) ApproveUserRequest request) {
        return ResponseEntity.ok(userManagementService.approveUser(id, request != null ? request.warehouseIds() : null));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<UserResponse> rejectUser(@PathVariable Long id,
                                                   @Valid @RequestBody(required = false) RejectUserRequest request) {
        String reason = request != null ? request.reason() : null;
        return ResponseEntity.ok(userManagementService.rejectUser(id, reason));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<UserResponse> updateStatus(@PathVariable Long id,
                                                     @Valid @RequestBody UpdateUserStatusRequest request) {
        return ResponseEntity.ok(userManagementService.updateStatus(id, request.status()));
    }

    @PutMapping("/{id}/role")
    public ResponseEntity<UserResponse> updateRole(@PathVariable Long id,
                                                   @Valid @RequestBody UpdateUserRoleRequest request) {
        return ResponseEntity.ok(userManagementService.updateRole(id, request.role()));
    }

    @PutMapping("/{id}/warehouses")
    public ResponseEntity<UserResponse> updateWarehouses(@PathVariable Long id,
                                                         @Valid @RequestBody UpdateUserWarehousesRequest request) {
        return ResponseEntity.ok(userManagementService.updateWarehouses(id, request.warehouseIds()));
    }
}
