package com.fulfilliq.service;

import com.fulfilliq.dto.WarehouseRequest;
import com.fulfilliq.dto.WarehouseResponse;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.exception.DuplicateResourceException;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.security.AccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceTest {

    @Mock private WarehouseRepository warehouseRepository;
    @Mock private AuditService auditService;
    @Mock private AccessGuard accessGuard;
    @Mock private UserManagementService userManagementService;

    private WarehouseService warehouseService;

    @BeforeEach
    void setUp() {
        warehouseService = new WarehouseService(warehouseRepository, auditService, accessGuard, userManagementService);
    }

    @Test
    void createsWarehouseWithUppercaseCode() {
        WarehouseRequest request = new WarehouseRequest(
                "wh-del", "Delhi North Hub", "New Delhi", "Delhi", "India",
                new BigDecimal("210.00"), new BigDecimal("48.00"), true);
        when(warehouseRepository.existsByCodeIgnoreCase("WH-DEL")).thenReturn(false);
        when(warehouseRepository.save(any(Warehouse.class))).thenAnswer(inv -> {
            Warehouse w = inv.getArgument(0);
            w.setId(5L);
            return w;
        });

        WarehouseResponse response = warehouseService.createWarehouse(request);
        assertEquals(5L, response.id());
        assertEquals("WH-DEL", response.code());
        assertTrue(response.active());
    }

    @Test
    void rejectsDuplicateWarehouseCode() {
        WarehouseRequest request = new WarehouseRequest(
                "WH-MUM", "Duplicate Hub", "Mumbai", "Maharashtra", "India",
                new BigDecimal("10.00"), new BigDecimal("50.00"), true);
        when(warehouseRepository.existsByCodeIgnoreCase("WH-MUM")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> warehouseService.createWarehouse(request));
    }

    @Test
    void throwsNotFoundForMissingWarehouse() {
        when(warehouseRepository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> warehouseService.getWarehouseById(999L));
    }
}
