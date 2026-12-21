package com.fulfilliq.service;

import com.fulfilliq.config.AllocationProperties;
import com.fulfilliq.dto.OrderItemRequest;
import com.fulfilliq.dto.OrderResponse;
import com.fulfilliq.dto.PlaceOrderRequest;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.OrderRepository;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private InventoryRepository inventoryRepository;
    @Mock
    private WarehouseRepository warehouseRepository;
    @Mock
    private ProductRepository productRepository;

    private OrderService orderService;

    private Warehouse pune;
    private Product keyboard;
    private Inventory puneInventory;

    @BeforeEach
    void setUp() {
        AllocationProperties properties = new AllocationProperties();
        properties.setDistanceWeight(new BigDecimal("0.40"));
        properties.setCostWeight(new BigDecimal("0.60"));

        AllocationService allocationService = new AllocationService(
                warehouseRepository, inventoryRepository, productRepository, properties);

        orderService = new OrderService(orderRepository, inventoryRepository, warehouseRepository, allocationService);

        pune = new Warehouse("WH-PNQ", "Pune Central Depot", "Pune", "Maharashtra", "India",
                new BigDecimal("145.00"), new BigDecimal("40.00"), true);
        pune.setId(2L);

        keyboard = new Product("ELEC-KB-01", "Mechanical Keyboard Pro", "Desc", new BigDecimal("4000.00"), true);
        keyboard.setId(10L);

        puneInventory = new Inventory(pune, keyboard, 6);
        puneInventory.setId(100L);
    }

    @Test
    @DisplayName("Reserves inventory and saves order with allocation reasoning")
    void placesOrderAndReservesInventory() {
        PlaceOrderRequest request = new PlaceOrderRequest(
                "Aarav Sharma", "aarav@example.com", "12 MG Road, Pune",
                List.of(new OrderItemRequest(10L, 2))
        );

        when(productRepository.findAllById(anyCollection())).thenReturn(List.of(keyboard));
        when(warehouseRepository.findByActiveTrueOrderByCodeAsc()).thenReturn(List.of(pune));
        when(inventoryRepository.findStockSnapshots(anyCollection(), anyCollection()))
                .thenReturn(List.of(snapshot(2L, 10L, 6)));
        when(inventoryRepository.findByWarehouseIdAndProductIdForUpdate(2L, 10L))
                .thenReturn(Optional.of(puneInventory));
        when(warehouseRepository.findById(2L)).thenReturn(Optional.of(pune));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(50L);
            return o;
        });

        OrderResponse response = orderService.placeOrder(request);

        assertEquals(OrderStatus.ALLOCATED, response.status());
        assertEquals("WH-PNQ", response.allocatedWarehouseCode());
        assertEquals(new BigDecimal("8000.00"), response.itemsTotal());
        assertEquals(new BigDecimal("40.00"), response.fulfilmentCost());
        assertEquals(new BigDecimal("8040.00"), response.totalAmount());
        assertEquals(4, puneInventory.getQuantityAvailable());
        assertEquals(2, puneInventory.getQuantityReserved());
        assertTrue(response.allocationReasoning().contains("WH-PNQ"));
    }

    @Test
    @DisplayName("Cancels allocated order and restores stock exactly once")
    void cancelsOrderAndRestoresStock() {
        puneInventory.setQuantityAvailable(4);
        puneInventory.setQuantityReserved(2);

        Order order = new Order();
        order.setId(50L);
        order.setOrderNumber("ORD-20261221-TEST0001");
        order.setAllocatedWarehouse(pune);
        order.setStatus(OrderStatus.ALLOCATED);
        order.addItem(new OrderItem(keyboard, 2, keyboard.getUnitPrice()));

        when(orderRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(order));
        when(inventoryRepository.findByWarehouseIdAndProductIdForUpdate(2L, 10L))
                .thenReturn(Optional.of(puneInventory));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse cancelled = orderService.cancelOrder(50L, "Changed mind");

        assertEquals(OrderStatus.CANCELLED, cancelled.status());
        assertEquals("Changed mind", cancelled.cancellationReason());
        assertNotNull(cancelled.cancelledAt());
        assertEquals(6, puneInventory.getQuantityAvailable());
        assertEquals(0, puneInventory.getQuantityReserved());
    }

    @Test
    @DisplayName("Rejects duplicate cancellation without modifying inventory")
    void rejectsDuplicateCancellation() {
        Order order = new Order();
        order.setId(50L);
        order.setOrderNumber("ORD-20261221-TEST0001");
        order.setAllocatedWarehouse(pune);
        order.setStatus(OrderStatus.CANCELLED);

        when(orderRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(order));

        assertThrows(InvalidOrderStateException.class, () -> orderService.cancelOrder(50L, "Second cancel"));
        verify(inventoryRepository, never()).findByWarehouseIdAndProductIdForUpdate(any(), any());
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejects cancellation of already shipped order")
    void rejectsCancellationForShippedOrder() {
        Order order = new Order();
        order.setId(51L);
        order.setOrderNumber("ORD-20261221-SHIP0001");
        order.setAllocatedWarehouse(pune);
        order.setStatus(OrderStatus.SHIPPED);

        when(orderRepository.findByIdForUpdate(51L)).thenReturn(Optional.of(order));

        assertThrows(InvalidOrderStateException.class, () -> orderService.cancelOrder(51L, "Too late"));
        verify(inventoryRepository, never()).save(any());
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
