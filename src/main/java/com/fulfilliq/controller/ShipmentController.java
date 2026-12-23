package com.fulfilliq.controller;

import com.fulfilliq.dto.EnterpriseDtos.ShipmentResponse;
import com.fulfilliq.dto.EnterpriseDtos.UpdateShipmentStatusRequest;
import com.fulfilliq.entity.ShipmentStatus;
import com.fulfilliq.service.ShipmentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {

    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<ShipmentResponse>> list(@RequestParam(required = false) ShipmentStatus status) {
        return ResponseEntity.ok(shipmentService.listShipments(status));
    }

    @GetMapping("/order/{orderId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<ShipmentResponse>> getByOrder(@PathVariable Long orderId) {
        return ResponseEntity.ok(shipmentService.getByOrderId(orderId));
    }

    @GetMapping("/track/{trackingReference}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ShipmentResponse> track(@PathVariable String trackingReference) {
        return ResponseEntity.ok(shipmentService.trackByReference(trackingReference));
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','FULFILMENT_OPERATOR')")
    public ResponseEntity<ShipmentResponse> updateStatus(@PathVariable Long id,
                                                         @Valid @RequestBody UpdateShipmentStatusRequest request) {
        return ResponseEntity.ok(shipmentService.updateStatus(id, request));
    }
}
