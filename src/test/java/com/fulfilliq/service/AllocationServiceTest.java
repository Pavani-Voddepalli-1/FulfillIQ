package com.fulfilliq.service;

import com.fulfilliq.config.AllocationProperties;
import com.fulfilliq.dto.AllocationResultDto;
import com.fulfilliq.dto.OrderItemRequest;
import com.fulfilliq.entity.Product;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.ProductRepository;
import com.fulfilliq.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AllocationServiceTest {

    @Mock
    private WarehouseRepository warehouseRepository;
    @Mock
    private InventoryRepository inventoryRepository;
    @Mock
    private ProductRepository productRepository;

    private AllocationService allocationService;

    private Warehouse mumbai;
    private Warehouse pune;
    private Warehouse bengaluru;
    private Product keyboard;

    @BeforeEach
    void setUp() {
        AllocationProperties properties = new AllocationProperties();
        properties.setDistanceWeight(new BigDecimal("0.40"));
        properties.setCostWeight(new BigDecimal("0.60"));

        allocationService = new AllocationService(
                warehouseRepository, inventoryRepository, productRepository, properties);

        mumbai = warehouse(1L, "WH-MUM", "Mumbai West Hub", "18.50", "65.00");
        pune = warehouse(2L, "WH-PNQ", "Pune Central Depot", "145.00", "40.00");
        bengaluru = warehouse(3L, "WH-BLR", "Bengaluru South FC", "980.00", "28.00");

        keyboard = new Product("ELEC-KB-01", "Mechanical Keyboard Pro", "Desc", new BigDecimal("4299.00"), true);
        keyboard.setId(10L);
    }

    @Test
    @DisplayName("Selects warehouse with best weighted distance and cost score when all have stock")
    void selectsBalancedOptimalWarehouse() {
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc())
                .thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(
                        snapshot(1L, 10L, 12),
                        snapshot(2L, 10L, 6),
                        snapshot(3L, 10L, 35)
                ));
        when(productRepository.findAllById(anyCollection())).thenReturn(List.of(keyboard));

        AllocationResultDto result = allocationService.previewAllocation(
                List.of(new OrderItemRequest(10L, 2)));

        assertEquals("WH-PNQ", result.selectedWarehouseCode());
        assertEquals(3, result.candidates().size());
        assertTrue(result.reasoning().contains("WH-PNQ"));
        assertTrue(result.reasoning().contains("Outranked runner-up WH-BLR"));
    }

    @Test
    @DisplayName("Skips warehouse with insufficient stock and explains why it was excluded")
    void skipsUnderstockedWarehouseAndExplains() {
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc())
                .thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(
                        snapshot(1L, 10L, 12),
                        snapshot(2L, 10L, 4), // Not enough for 10 units
                        snapshot(3L, 10L, 35)
                ));

        AllocationResultDto result = allocationService.evaluateWarehouses(
                Map.of(10L, 10),
                Map.of(10L, keyboard),
                Set.of()
        );

        assertEquals("WH-BLR", result.selectedWarehouseCode());
        assertTrue(result.reasoning().contains("WH-PNQ"));
        assertTrue(result.reasoning().contains("Excluded"));
        assertTrue(result.candidates().stream()
                .anyMatch(c -> c.warehouseCode().equals("WH-PNQ") && !c.eligible()));
    }

    @Test
    @DisplayName("Throws InsufficientInventoryException when no single warehouse can fulfil the order")
    void throwsWhenNoWarehouseHasEnoughStock() {
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc())
                .thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(
                        snapshot(1L, 10L, 2),
                        snapshot(2L, 10L, 3),
                        snapshot(3L, 10L, 4)
                ));

        InsufficientInventoryException ex = assertThrows(
                InsufficientInventoryException.class,
                () -> allocationService.evaluateWarehouses(Map.of(10L, 5), Map.of(10L, keyboard), Set.of())
        );

        assertTrue(ex.getMessage().contains("WH-MUM"));
        assertTrue(ex.getMessage().contains("WH-PNQ"));
        assertTrue(ex.getMessage().contains("WH-BLR"));
    }

    @Test
    @DisplayName("Merges duplicate product items and sorts keys by product ID")
    void consolidatesDuplicateProductQuantities() {
        Map<Long, Integer> consolidated = allocationService.consolidateQuantities(List.of(
                new OrderItemRequest(30L, 1),
                new OrderItemRequest(10L, 2),
                new OrderItemRequest(30L, 4)
        ));

        assertEquals(List.of(10L, 30L), List.copyOf(consolidated.keySet()));
        assertEquals(2, consolidated.get(10L));
        assertEquals(5, consolidated.get(30L));
    }

    private Warehouse warehouse(Long id, String code, String name, String distance, String cost) {
        Warehouse w = new Warehouse(code, name, "City", "State", "India",
                new BigDecimal(distance), new BigDecimal(cost), true);
        w.setId(id);
        return w;
    }

    private InventoryRepository.StockSnapshot snapshot(Long warehouseId, Long productId, int qty) {
        return new InventoryRepository.StockSnapshot() {
            @Override
            public Long getWarehouseId() {
                return warehouseId;
            }

            @Override
            public Long getProductId() {
                return productId;
            }

            @Override
            public int getQuantityAvailable() {
                return qty;
            }
        };
    }
}
