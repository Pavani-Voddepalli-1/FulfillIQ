package com.fulfilliq.service;

import com.fulfilliq.dto.EnterpriseDtos.InventoryAdjustmentRequest;
import com.fulfilliq.dto.EnterpriseDtos.InventoryMovementResponse;
import com.fulfilliq.dto.InventoryResponse;
import com.fulfilliq.dto.InventoryUpsertRequest;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.InventoryMovementRepository;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.UserRepository;
import com.fulfilliq.security.AccessGuard;
import com.fulfilliq.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository movementRepository;
    private final WarehouseService warehouseService;
    private final ProductService productService;
    private final AccessGuard accessGuard;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final UserRepository userRepository;

    public InventoryService(InventoryRepository inventoryRepository,
                            InventoryMovementRepository movementRepository,
                            WarehouseService warehouseService,
                            ProductService productService,
                            AccessGuard accessGuard,
                            AuditService auditService,
                            NotificationService notificationService,
                            UserRepository userRepository) {
        this.inventoryRepository = inventoryRepository;
        this.movementRepository = movementRepository;
        this.warehouseService = warehouseService;
        this.productService = productService;
        this.accessGuard = accessGuard;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
    }

    @Transactional
    public InventoryResponse upsertInventory(InventoryUpsertRequest request) {
        accessGuard.requireWarehouseAccess(request.warehouseId());
        Warehouse warehouse = warehouseService.findEntityById(request.warehouseId());
        Product product = productService.findEntityById(request.productId());

        Inventory inventory = inventoryRepository
                .findByWarehouseIdAndProductIdForUpdate(warehouse.getId(), product.getId())
                .orElseGet(() -> new Inventory(warehouse, product, 0));

        int before = inventory.getQuantityAvailable();
        int reserved = inventory.getQuantityReserved();
        int after = request.quantityAvailable();
        inventory.setQuantityAvailable(after);
        Inventory saved = inventoryRepository.save(inventory);

        String actor = currentActorEmail();
        movementRepository.save(new InventoryMovement(
                warehouse, product, MovementType.RECONCILIATION, after - before,
                before, after, reserved, reserved,
                "Direct stock count reconciliation", "INVENTORY", String.valueOf(saved.getId()), actor
        ));

        auditService.record("INVENTORY_SET", "INVENTORY", saved.getId(),
                warehouse.getCode() + " / " + product.getSku() + " available set from " + before + " to " + after + ".");
        checkLowStockAlert(saved);
        return InventoryResponse.from(saved);
    }

    @Transactional
    public InventoryResponse adjustInventory(InventoryAdjustmentRequest request) {
        accessGuard.requireWarehouseAccess(request.warehouseId());
        Warehouse warehouse = warehouseService.findEntityById(request.warehouseId());
        Product product = productService.findEntityById(request.productId());

        Inventory inventory = inventoryRepository
                .findByWarehouseIdAndProductIdForUpdate(warehouse.getId(), product.getId())
                .orElseGet(() -> new Inventory(warehouse, product, 0));

        int before = inventory.getQuantityAvailable();
        int reserved = inventory.getQuantityReserved();
        int delta = request.quantityDelta();

        if (request.movementType() == MovementType.DAMAGE) {
            int damagedUnits = Math.abs(delta);
            if (before < damagedUnits) {
                throw new InsufficientInventoryException(
                        "Cannot record " + damagedUnits + " damaged units; only " + before + " available.");
            }
            inventory.setQuantityAvailable(before - damagedUnits);
            inventory.setQuantityDamaged(inventory.getQuantityDamaged() + damagedUnits);
            delta = -damagedUnits;
        } else {
            int nextAvailable = before + delta;
            if (nextAvailable < 0) {
                throw new InsufficientInventoryException(
                        "Adjustment would result in negative stock (current available: " + before + ").");
            }
            inventory.setQuantityAvailable(nextAvailable);
        }

        if (request.batchNumber() != null) {
            inventory.setBatchNumber(request.batchNumber().trim());
        }
        if (request.expiryDate() != null) {
            inventory.setExpiryDate(request.expiryDate());
        }

        Inventory saved = inventoryRepository.save(inventory);
        String actor = currentActorEmail();
        movementRepository.save(new InventoryMovement(
                warehouse, product, request.movementType(), delta,
                before, saved.getQuantityAvailable(), reserved, saved.getQuantityReserved(),
                request.reason().trim(), "INVENTORY_ADJUSTMENT", String.valueOf(saved.getId()), actor
        ));

        auditService.record("INVENTORY_ADJUSTED", "INVENTORY", saved.getId(),
                warehouse.getCode() + " / " + product.getSku() + " (" + request.movementType() + " " + delta
                        + "): " + request.reason().trim());
        checkLowStockAlert(saved);
        return InventoryResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventory(Long warehouseId, Long productId) {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();

        if (warehouseId != null && productId != null) {
            accessGuard.requireWarehouseAccess(warehouseId);
            Inventory inventory = inventoryRepository.findByWarehouseIdAndProductId(warehouseId, productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Inventory record not found for warehouseId=" + warehouseId + " and productId=" + productId));
            return List.of(InventoryResponse.from(inventory));
        }
        if (warehouseId != null) {
            return getInventoryByWarehouse(warehouseId);
        }
        if (productId != null) {
            return inventoryRepository.findByProductIdOrderByWarehouseCodeAsc(productId).stream()
                    .filter(i -> scopedIds == null || scopedIds.contains(i.getWarehouse().getId()))
                    .map(InventoryResponse::from)
                    .toList();
        }
        return inventoryRepository.findAll().stream()
                .filter(i -> scopedIds == null || scopedIds.contains(i.getWarehouse().getId()))
                .map(InventoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventoryByWarehouse(Long warehouseId) {
        accessGuard.requireWarehouseAccess(warehouseId);
        warehouseService.findEntityById(warehouseId);
        return inventoryRepository.findByWarehouseIdOrderByProductSkuAsc(warehouseId).stream()
                .map(InventoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventoryByProduct(Long productId) {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();
        productService.findEntityById(productId);
        return inventoryRepository.findByProductIdOrderByWarehouseCodeAsc(productId).stream()
                .filter(i -> scopedIds == null || scopedIds.contains(i.getWarehouse().getId()))
                .map(InventoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementResponse> getMovements(Long warehouseId, Long productId) {
        Set<Long> scopedIds = accessGuard.scopedWarehouseIdsOrNull();
        if (warehouseId != null) {
            accessGuard.requireWarehouseAccess(warehouseId);
        }
        List<InventoryMovement> list;
        if (warehouseId != null && productId != null) {
            list = movementRepository.findTop200ByWarehouseIdAndProductIdOrderByCreatedAtDesc(warehouseId, productId);
        } else if (warehouseId != null) {
            list = movementRepository.findTop200ByWarehouseIdOrderByCreatedAtDesc(warehouseId);
        } else if (productId != null) {
            list = movementRepository.findTop200ByProductIdOrderByCreatedAtDesc(productId);
        } else {
            list = movementRepository.findTop200ByOrderByCreatedAtDesc();
        }
        return list.stream()
                .filter(m -> scopedIds == null || scopedIds.contains(m.getWarehouse().getId()))
                .map(InventoryMovementResponse::from)
                .toList();
    }

    public void checkLowStockAlert(Inventory inventory) {
        int threshold = Math.max(inventory.getProduct().getSafetyStock(), 5);
        if (inventory.getQuantityAvailable() <= threshold) {
            String title = inventory.getQuantityAvailable() == 0
                    ? "Stockout: " + inventory.getProduct().getSku()
                    : "Low stock: " + inventory.getProduct().getSku();
            String msg = inventory.getWarehouse().getCode() + " has " + inventory.getQuantityAvailable()
                    + " available unit(s) of " + inventory.getProduct().getName()
                    + " (safety threshold: " + threshold + ").";
            Long targetWhId = inventory.getWarehouse().getId();
            userRepository.findByRoleOrderByFullNameAsc(Role.INVENTORY_MANAGER).stream()
                    .filter(u -> u.getStatus() == AccountStatus.ACTIVE
                            && u.getAssignedWarehouses().stream().anyMatch(w -> w.getId().equals(targetWhId)))
                    .forEach(u -> notificationService.notifyUser(u.getId(), NotificationType.LOW_STOCK,
                            title, msg, "INVENTORY", inventory.getId()));
            notificationService.notifyRole(Role.OPERATIONS_MANAGER, NotificationType.LOW_STOCK,
                    title, msg, "INVENTORY", inventory.getId());
        }
    }

    private String currentActorEmail() {
        return accessGuard.currentUserOptional().map(UserPrincipal::getEmail).orElse("system");
    }
}
