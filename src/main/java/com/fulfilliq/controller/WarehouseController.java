package com.fulfilliq.controller;

import com.fulfilliq.dto.AuthDtos.UserResponse;
import com.fulfilliq.dto.WarehouseRequest;
import com.fulfilliq.dto.WarehouseResponse;
import com.fulfilliq.service.WarehouseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/warehouses")
public class WarehouseController {

    private final WarehouseService warehouseService;

    public WarehouseController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER')")
    public ResponseEntity<WarehouseResponse> createWarehouse(@Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(warehouseService.createWarehouse(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER')")
    public ResponseEntity<WarehouseResponse> updateWarehouse(@PathVariable Long id,
                                                             @Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.ok(warehouseService.updateWarehouse(id, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','FULFILMENT_OPERATOR','ANALYST')")
    public ResponseEntity<WarehouseResponse> getWarehouse(@PathVariable Long id) {
        return ResponseEntity.ok(warehouseService.getWarehouseById(id));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','FULFILMENT_OPERATOR','ANALYST')")
    public ResponseEntity<List<WarehouseResponse>> getAllWarehouses() {
        return ResponseEntity.ok(warehouseService.getAllWarehouses());
    }

    @GetMapping("/{id}/staff")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER')")
    public ResponseEntity<List<UserResponse>> getAssignedStaff(@PathVariable Long id) {
        return ResponseEntity.ok(warehouseService.getAssignedStaff(id));
    }
}
