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

    @Mock private WarehouseRepository warehouseRepository;
    @Mock private InventoryRepository inventoryRepository;
    @Mock private ProductRepository productRepository;

    private AllocationService allocationService;
    private AllocationProperties properties;
    private Warehouse mumbai, pune, bengaluru;
    private Product keyboard;

    @BeforeEach
    void setUp() {
        properties = new AllocationProperties();
        properties.setDistanceWeight(new BigDecimal("0.40"));
        properties.setCostWeight(new BigDecimal("0.60"));
        properties.setCapacityWeight(BigDecimal.ZERO);
        properties.setTimeWeight(BigDecimal.ZERO);
        properties.setAllowSplitFulfilment(false);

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
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc()).thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(snapshot(1L, 10L, 12), snapshot(2L, 10L, 6), snapshot(3L, 10L, 35)));
        when(productRepository.findAllById(anyCollection())).thenReturn(List.of(keyboard));

        AllocationResultDto result = allocationService.previewAllocation(List.of(new OrderItemRequest(10L, 2)));

        assertEquals("WH-PNQ", result.selectedWarehouseCode());
        assertFalse(result.splitFulfilment());
        assertTrue(result.reasoning().contains("WH-PNQ"));
        assertTrue(result.reasoning().contains("Outranked runner-up WH-BLR"));
    }

    @Test
    @DisplayName("Skips warehouse with insufficient stock and explains why it was excluded")
    void skipsUnderstockedWarehouseAndExplains() {
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc()).thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(snapshot(1L, 10L, 12), snapshot(2L, 10L, 4), snapshot(3L, 10L, 35)));

        AllocationResultDto result = allocationService.evaluateWarehouses(
                Map.of(10L, 10), Map.of(10L, keyboard), Set.of());

        assertEquals("WH-BLR", result.selectedWarehouseCode());
        assertTrue(result.reasoning().contains("Excluded"));
        assertTrue(result.candidates().stream().anyMatch(c -> c.warehouseCode().equals("WH-PNQ") && !c.eligible()));
    }

    @Test
    @DisplayName("Constructs split fulfilment plan across multiple warehouses when enabled")
    void buildsSplitFulfilmentPlanWhenSingleWarehouseInsufficient() {
        properties.setAllowSplitFulfilment(true);
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc()).thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(snapshot(1L, 10L, 2), snapshot(2L, 10L, 3), snapshot(3L, 10L, 4)));

        AllocationResultDto result = allocationService.evaluateWarehouses(
                Map.of(10L, 6), Map.of(10L, keyboard), Set.of());

        assertTrue(result.splitFulfilment());
        assertTrue(result.splitPlan().size() >= 2);
        assertEquals(6, result.splitPlan().stream().mapToInt(AllocationResultDto.SplitAllocationLineDto::quantity).sum());
    }

    @Test
    @DisplayName("Minimal-split algorithm chooses fewest warehouses needed instead of splitting across extra hubs")
    void minimisesNumberOfWarehousesInSplitPlan() {
        properties.setAllowSplitFulfilment(true);
        Product monitor = new Product("ELEC-MN-04", "Monitor", "Desc", new BigDecimal("18999.00"), true);
        monitor.setId(20L);

        // WH-MUM holds 1 KB + 1 MN (2 units total), WH-PNQ holds 1 KB + 1 MN (2 units total), WH-BLR holds 5 KB + 5 MN
        // Demand: 5 KB + 2 MN => Single hub WH-BLR covers ALL! Test split case: 6 KB + 2 MN
        // WH-BLR covers 7 of 8 units (5 KB + 2 MN), leaving only 1 KB from WH-PNQ => 2 hubs total (not 3!)
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc()).thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(
                        snapshot(1L, 10L, 1), snapshot(1L, 20L, 1),
                        snapshot(2L, 10L, 1), snapshot(2L, 20L, 1),
                        snapshot(3L, 10L, 5), snapshot(3L, 20L, 5)
                ));

        AllocationResultDto result = allocationService.evaluateWarehouses(
                Map.of(10L, 6, 20L, 2), Map.of(10L, keyboard, 20L, monitor), Set.of());

        assertTrue(result.splitFulfilment());
        long distinctWarehouses = result.splitPlan().stream()
                .map(AllocationResultDto.SplitAllocationLineDto::warehouseCode)
                .distinct()
                .count();
        assertEquals(2L, distinctWarehouses, "Greedy set-cover should use only 2 hubs (WH-BLR + 1 hub), not 3");
        assertTrue(result.reasoning().contains("minimised shipments to 2"));
    }

    @Test
    @DisplayName("Throws InsufficientInventoryException when aggregate stock is insufficient")
    void throwsWhenNoWarehouseHasEnoughStock() {
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc()).thenReturn(List.of(bengaluru, mumbai, pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(snapshot(1L, 10L, 2), snapshot(2L, 10L, 3), snapshot(3L, 10L, 4)));

        assertThrows(InsufficientInventoryException.class,
                () -> allocationService.evaluateWarehouses(Map.of(10L, 5), Map.of(10L, keyboard), Set.of()));
    }

    private Warehouse warehouse(Long id, String code, String name, String distance, String cost) {
        Warehouse w = new Warehouse(code, name, "City", "State", "India",
                new BigDecimal(distance), new BigDecimal(cost), true);
        w.setId(id);
        return w;
    }

    private InventoryRepository.StockSnapshot snapshot(Long warehouseId, Long productId, int qty) {
        return new InventoryRepository.StockSnapshot() {
            @Override public Long getWarehouseId() { return warehouseId; }
            @Override public Long getProductId() { return productId; }
            @Override public int getQuantityAvailable() { return qty; }
        };
    }
}
