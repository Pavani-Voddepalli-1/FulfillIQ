package com.fulfilliq.controller;

import com.fulfilliq.dto.AuthDtos.AssignedWarehouseDto;
import com.fulfilliq.dto.EnterpriseDtos.CreateTransferRequest;
import com.fulfilliq.dto.EnterpriseDtos.TransferResponse;
import com.fulfilliq.entity.TransferStatus;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.service.StockTransferService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/transfers")
public class StockTransferController {

    private final StockTransferService transferService;
    private final WarehouseRepository warehouseRepository;

    public StockTransferController(StockTransferService transferService, WarehouseRepository warehouseRepository) {
        this.transferService = transferService;
        this.warehouseRepository = warehouseRepository;
    }

    @GetMapping("/hub-options")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER')")
    public ResponseEntity<List<AssignedWarehouseDto>> hubOptions() {
        return ResponseEntity.ok(warehouseRepository.findByActiveTrueOrderByCodeAsc().stream()
                .map(AssignedWarehouseDto::from)
                .toList());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','ANALYST')")
    public ResponseEntity<List<TransferResponse>> list(@RequestParam(required = false) TransferStatus status) {
        return ResponseEntity.ok(transferService.listTransfers(status));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','INVENTORY_MANAGER','WAREHOUSE_MANAGER')")
    public ResponseEntity<TransferResponse> create(@Valid @RequestBody CreateTransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(transferService.createRequest(request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER')")
    public ResponseEntity<TransferResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.approve(id));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER')")
    public ResponseEntity<TransferResponse> reject(@PathVariable Long id,
                                                   @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(transferService.reject(id, body != null ? body.get("reason") : null));
    }

    @PostMapping("/{id}/dispatch")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER')")
    public ResponseEntity<TransferResponse> dispatch(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.dispatch(id));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER')")
    public ResponseEntity<TransferResponse> receive(@PathVariable Long id) {
        return ResponseEntity.ok(transferService.receive(id));
    }
}
