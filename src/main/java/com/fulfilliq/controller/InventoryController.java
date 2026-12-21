package com.fulfilliq.controller;

import com.fulfilliq.dto.InventoryResponse;
import com.fulfilliq.dto.InventoryUpsertRequest;
import com.fulfilliq.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<InventoryResponse> setInventory(@Valid @RequestBody InventoryUpsertRequest request) {
        return ResponseEntity.ok(inventoryService.upsertInventory(request));
    }

    @PutMapping
    public ResponseEntity<InventoryResponse> updateInventory(@Valid @RequestBody InventoryUpsertRequest request) {
        return ResponseEntity.ok(inventoryService.upsertInventory(request));
    }

    @GetMapping
    public ResponseEntity<List<InventoryResponse>> getInventory(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId) {
        return ResponseEntity.ok(inventoryService.getInventory(warehouseId, productId));
    }

    @GetMapping("/warehouse/{warehouseId}")
    public ResponseEntity<List<InventoryResponse>> getByWarehouse(@PathVariable Long warehouseId) {
        return ResponseEntity.ok(inventoryService.getInventoryByWarehouse(warehouseId));
    }

    @GetMapping("/product/{productId}")
    public ResponseEntity<List<InventoryResponse>> getByProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(inventoryService.getInventoryByProduct(productId));
    }
}
