package com.fulfilliq.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fulfilliq.dto.*;
import com.fulfilliq.entity.Inventory;
import com.fulfilliq.entity.Order;
import com.fulfilliq.entity.OrderStatus;
import com.fulfilliq.entity.Product;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.OrderRepository;
import com.fulfilliq.repository.ProductRepository;
import com.fulfilliq.repository.WarehouseRepository;
import com.fulfilliq.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FulfillIqIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderService orderService;

    private Warehouse mumbai;
    private Warehouse pune;
    private Warehouse bengaluru;
    private Product keyboard;
    private Product monitor;

    @BeforeEach
    void setUp() {
        orderRepository.deleteAll();
        inventoryRepository.deleteAll();
        productRepository.deleteAll();
        warehouseRepository.deleteAll();

        mumbai = warehouseRepository.save(new Warehouse(
                "WH-MUM", "Mumbai West Hub", "Mumbai", "Maharashtra", "India",
                new BigDecimal("18.50"), new BigDecimal("65.00"), true));
        pune = warehouseRepository.save(new Warehouse(
                "WH-PNQ", "Pune Central Depot", "Pune", "Maharashtra", "India",
                new BigDecimal("145.00"), new BigDecimal("40.00"), true));
        bengaluru = warehouseRepository.save(new Warehouse(
                "WH-BLR", "Bengaluru South FC", "Bengaluru", "Karnataka", "India",
                new BigDecimal("980.00"), new BigDecimal("28.00"), true));

        keyboard = productRepository.save(new Product(
                "ELEC-KB-01", "Mechanical Keyboard Pro", "Wireless mechanical keyboard",
                new BigDecimal("4299.00"), true));
        monitor = productRepository.save(new Product(
                "ELEC-MN-04", "27-inch QHD Monitor", "IPS QHD monitor",
                new BigDecimal("18999.00"), true));

        inventoryRepository.saveAll(List.of(
                new Inventory(mumbai, keyboard, 12),
                new Inventory(pune, keyboard, 6),
                new Inventory(bengaluru, keyboard, 35),
                new Inventory(mumbai, monitor, 3),
                new Inventory(pune, monitor, 2),
                new Inventory(bengaluru, monitor, 15)
        ));
    }

    @Test
    @DisplayName("Health endpoint reports UP with database reachable")
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.service").value("FulfillIQ"));
    }

    @Test
    @DisplayName("End-to-end order placement selects optimal warehouse, reserves stock, cancels and restores")
    void fullOrderLifecycleWorks() throws Exception {
        PlaceOrderRequest request = new PlaceOrderRequest(
                "Priya Nair",
                "priya@example.com",
                "44 Bandra West, Mumbai",
                List.of(new OrderItemRequest(keyboard.getId(), 2))
        );

        String responseBody = mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allocatedWarehouseCode").value("WH-PNQ"))
                .andExpect(jsonPath("$.status").value("ALLOCATED"))
                .andExpect(jsonPath("$.allocationReasoning").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString();

        OrderResponse created = objectMapper.readValue(responseBody, OrderResponse.class);

        Inventory afterOrder = inventoryRepository
                .findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow();
        assertEquals(4, afterOrder.getQuantityAvailable());
        assertEquals(2, afterOrder.getQuantityReserved());

        // Retrieve order history filtered by customer email
        mockMvc.perform(get("/api/orders").param("customerEmail", "priya@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].orderNumber").value(created.orderNumber()));

        // Cancel order and confirm inventory is restored
        mockMvc.perform(post("/api/orders/{id}/cancel", created.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Customer requested cancellation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        Inventory afterCancel = inventoryRepository
                .findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow();
        assertEquals(6, afterCancel.getQuantityAvailable());
        assertEquals(0, afterCancel.getQuantityReserved());

        // Duplicate cancellation must return 409 Conflict and NOT double-restore stock
        mockMvc.perform(post("/api/orders/{id}/cancel", created.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate attempt\"}"))
                .andExpect(status().isConflict());

        Inventory afterDuplicateCancel = inventoryRepository
                .findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow();
        assertEquals(6, afterDuplicateCancel.getQuantityAvailable());
        assertEquals(0, afterDuplicateCancel.getQuantityReserved());
    }

    @Test
    @DisplayName("Falls back to eligible warehouse when optimal warehouse lacks stock")
    void fallsBackWhenOptimalWarehouseInsufficient() throws Exception {
        PlaceOrderRequest request = new PlaceOrderRequest(
                "Rohan Verma",
                "rohan@example.com",
                "8 Indiranagar, Bengaluru",
                List.of(new OrderItemRequest(monitor.getId(), 5))
        );

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allocatedWarehouseCode").value("WH-BLR"))
                .andExpect(jsonPath("$.allocationReasoning").value(
                        org.hamcrest.Matchers.containsString("WH-PNQ")));
    }

    @Test
    @DisplayName("Returns 409 Conflict on insufficient stock across all warehouses")
    void returnsConflictWhenStockInsufficient() throws Exception {
        PlaceOrderRequest request = new PlaceOrderRequest(
                "Kiran Joshi",
                "kiran@example.com",
                "10 Shivajinagar, Pune",
                List.of(new OrderItemRequest(monitor.getId(), 100))
        );

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("No single warehouse has sufficient inventory")));
    }

    @Test
    @DisplayName("Returns 400 Bad Request with field errors for invalid order payload")
    void validatesOrderRequest() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"\",\"customerEmail\":\"not-an-email\",\"shippingAddress\":\"\",\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.customerName").exists())
                .andExpect(jsonPath("$.fieldErrors.customerEmail").exists())
                .andExpect(jsonPath("$.fieldErrors.items").exists());
    }

    @Test
    @DisplayName("Prevents overselling when multiple concurrent orders compete for limited stock")
    void preventsOversellingUnderConcurrency() throws Exception {
        // Leave exactly 3 units of monitor ONLY in Bengaluru; 0 in Mumbai and Pune
        Inventory mumInv = inventoryRepository.findByWarehouseIdAndProductId(mumbai.getId(), monitor.getId()).orElseThrow();
        mumInv.setQuantityAvailable(0);
        Inventory pnqInv = inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), monitor.getId()).orElseThrow();
        pnqInv.setQuantityAvailable(0);
        Inventory blrInv = inventoryRepository.findByWarehouseIdAndProductId(bengaluru.getId(), monitor.getId()).orElseThrow();
        blrInv.setQuantityAvailable(3);
        inventoryRepository.saveAll(List.of(mumInv, pnqInv, blrInv));

        int concurrentRequests = 8;
        ExecutorService executor = Executors.newFixedThreadPool(concurrentRequests);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < concurrentRequests; i++) {
            final int idx = i;
            futures.add(executor.submit(() -> {
                try {
                    startLatch.await();
                    orderService.placeOrder(new PlaceOrderRequest(
                            "Buyer " + idx,
                            "buyer" + idx + "@example.com",
                            "Address " + idx,
                            List.of(new OrderItemRequest(monitor.getId(), 1))
                    ));
                    successCount.incrementAndGet();
                } catch (InsufficientInventoryException ex) {
                    failureCount.incrementAndGet();
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }));
        }

        startLatch.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertEquals(3, successCount.get(), "Exactly 3 orders should succeed for 3 units in stock");
        assertEquals(5, failureCount.get(), "Remaining 5 orders must fail with InsufficientInventoryException");

        Inventory finalBlr = inventoryRepository.findByWarehouseIdAndProductId(bengaluru.getId(), monitor.getId()).orElseThrow();
        assertEquals(0, finalBlr.getQuantityAvailable());
        assertEquals(3, finalBlr.getQuantityReserved());
    }

    @Test
    @DisplayName("Prevents duplicate stock restoration when concurrent cancel requests arrive")
    void preventsDuplicateStockRestorationUnderConcurrency() throws Exception {
        OrderResponse placed = orderService.placeOrder(new PlaceOrderRequest(
                "Meera Patel",
                "meera@example.com",
                "90 FC Road, Pune",
                List.of(new OrderItemRequest(keyboard.getId(), 2))
        ));

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger cancelledCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                try {
                    startLatch.await();
                    orderService.cancelOrder(placed.id(), "Concurrent cancel test");
                    cancelledCount.incrementAndGet();
                } catch (InvalidOrderStateException ex) {
                    conflictCount.incrementAndGet();
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }));
        }

        startLatch.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertEquals(1, cancelledCount.get(), "Exactly one cancellation must succeed");
        assertEquals(3, conflictCount.get(), "Remaining cancellations must be rejected");

        Inventory restored = inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow();
        assertEquals(6, restored.getQuantityAvailable());
        assertEquals(0, restored.getQuantityReserved());
    }
}
