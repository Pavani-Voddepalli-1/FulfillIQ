package com.fulfilliq.controller;

import com.fulfilliq.dto.AllocationPreviewRequest;
import com.fulfilliq.dto.AllocationResultDto;
import com.fulfilliq.service.AllocationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/allocation")
public class AllocationController {

    private final AllocationService allocationService;

    public AllocationController(AllocationService allocationService) {
        this.allocationService = allocationService;
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATIONS_MANAGER','WAREHOUSE_MANAGER','INVENTORY_MANAGER','ANALYST')")
    public ResponseEntity<AllocationResultDto> previewAllocation(
            @Valid @RequestBody AllocationPreviewRequest request) {
        return ResponseEntity.ok(allocationService.previewAllocation(request.items()));
    }
}
