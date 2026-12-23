package com.fulfilliq.controller;

import com.fulfilliq.dto.EnterpriseDtos.InventoryAdjustmentRequest;
import com.fulfilliq.dto.EnterpriseDtos.InventoryMovementResponse;
import com.fulfilliq.dto.InventoryResponse;
import com.fulfilliq.dto.InventoryUpsertRequest;
import com.fulfilliq.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER')")
    public ResponseEntity<InventoryResponse> setInventory(@Valid @RequestBody InventoryUpsertRequest request) {
        return ResponseEntity.ok(inventoryService.upsertInventory(request));
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER')")
    public ResponseEntity<InventoryResponse> updateInventory(@Valid @RequestBody InventoryUpsertRequest request) {
        return ResponseEntity.ok(inventoryService.upsertInventory(request));
    }

    @PostMapping("/adjust")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER')")
    public ResponseEntity<InventoryResponse> adjustInventory(@Valid @RequestBody InventoryAdjustmentRequest request) {
        return ResponseEntity.ok(inventoryService.adjustInventory(request));
    }

    @GetMapping("/movements")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','ANALYST')")
    public ResponseEntity<List<InventoryMovementResponse>> getMovements(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId) {
        return ResponseEntity.ok(inventoryService.getMovements(warehouseId, productId));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','FULFILMENT_OPERATOR','ANALYST')")
    public ResponseEntity<List<InventoryResponse>> getInventory(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId) {
        return ResponseEntity.ok(inventoryService.getInventory(warehouseId, productId));
    }

    @GetMapping("/warehouse/{warehouseId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','FULFILMENT_OPERATOR','ANALYST')")
    public ResponseEntity<List<InventoryResponse>> getByWarehouse(@PathVariable Long warehouseId) {
        return ResponseEntity.ok(inventoryService.getInventoryByWarehouse(warehouseId));
    }

    @GetMapping("/product/{productId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','FULFILMENT_OPERATOR','ANALYST')")
    public ResponseEntity<List<InventoryResponse>> getByProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(inventoryService.getInventoryByProduct(productId));
    }
}
