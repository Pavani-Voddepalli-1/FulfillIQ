package com.fulfilliq.security;

import com.fulfilliq.entity.Order;
import com.fulfilliq.entity.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;

/**
 * Enforces fine-grained warehouse-level and customer-ownership access restrictions.
 */
@Component
public class AccessGuard {

    public Optional<UserPrincipal> currentUserOptional() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return Optional.of(principal);
        }
        return Optional.empty();
    }

    public UserPrincipal requireUser() {
        return currentUserOptional()
                .orElseThrow(() -> new AccessDeniedException("Authentication is required to access this resource."));
    }

    public boolean hasGlobalWarehouseAccess(UserPrincipal user) {
        return user.getRole() == Role.SUPER_ADMIN
                || user.getRole() == Role.OPERATIONS_MANAGER
                || user.getRole() == Role.ANALYST;
    }

    public boolean isWarehouseScopedRole(Role role) {
        return role == Role.WAREHOUSE_MANAGER
                || role == Role.INVENTORY_MANAGER
                || role == Role.FULFILMENT_OPERATOR;
    }

    public void requireWarehouseAccess(Long warehouseId) {
        UserPrincipal user = requireUser();
        if (warehouseId == null) {
            throw new AccessDeniedException("Warehouse identifier is required for authorization.");
        }
        if (hasGlobalWarehouseAccess(user)) {
            return;
        }
        if (isWarehouseScopedRole(user.getRole()) && user.getAssignedWarehouseIds().contains(warehouseId)) {
            return;
        }
        throw new AccessDeniedException("You are not authorized to access or modify this warehouse.");
    }

    public void requireAnyWarehouseAccess(Long warehouseIdA, Long warehouseIdB) {
        UserPrincipal user = requireUser();
        if (hasGlobalWarehouseAccess(user)) {
            return;
        }
        if (isWarehouseScopedRole(user.getRole())) {
            Set<Long> assigned = user.getAssignedWarehouseIds();
            if ((warehouseIdA != null && assigned.contains(warehouseIdA))
                    || (warehouseIdB != null && assigned.contains(warehouseIdB))) {
                return;
            }
        }
        throw new AccessDeniedException("You are not authorized to access or initiate operations for these warehouses.");
    }

    public Set<Long> scopedWarehouseIdsOrNull() {
        UserPrincipal user = requireUser();
        if (isWarehouseScopedRole(user.getRole())) {
            return user.getAssignedWarehouseIds();
        }
        return null;
    }

    public void requireOrderReadAccess(Order order) {
        UserPrincipal user = requireUser();
        if (hasGlobalWarehouseAccess(user)) {
            return;
        }
        if (user.getRole() == Role.CUSTOMER) {
            boolean ownsById = order.getCustomerUserId() != null && order.getCustomerUserId().equals(user.getId());
            boolean ownsByEmail = order.getCustomerEmail() != null
                    && order.getCustomerEmail().equalsIgnoreCase(user.getEmail());
            if (ownsById || ownsByEmail) {
                return;
            }
            throw new AccessDeniedException("You may only view your own orders.");
        }
        if (isWarehouseScopedRole(user.getRole())) {
            Long whId = order.getAllocatedWarehouse() != null ? order.getAllocatedWarehouse().getId() : null;
            boolean assignedToPrimary = whId != null && user.getAssignedWarehouseIds().contains(whId);
            boolean assignedToSplit = order.getAllocations().stream()
                    .anyMatch(a -> user.getAssignedWarehouseIds().contains(a.getWarehouse().getId()));
            if (assignedToPrimary || assignedToSplit) {
                return;
            }
            throw new AccessDeniedException("This order is outside your assigned warehouse(s).");
        }
        throw new AccessDeniedException("You do not have permission to view this order.");
    }
}
