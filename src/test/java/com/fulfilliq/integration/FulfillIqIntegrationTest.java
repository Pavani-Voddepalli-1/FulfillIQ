package com.fulfilliq.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fulfilliq.dto.*;
import com.fulfilliq.dto.AuthDtos.*;
import com.fulfilliq.dto.EnterpriseDtos.*;
import com.fulfilliq.entity.*;
import com.fulfilliq.exception.InsufficientInventoryException;
import com.fulfilliq.exception.InvalidOrderStateException;
import com.fulfilliq.repository.*;
import com.fulfilliq.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FulfillIqIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryRepository inventoryRepository;
    @Autowired private InventoryMovementRepository movementRepository;
    @Autowired private StockTransferRepository transferRepository;
    @Autowired private ShipmentRepository shipmentRepository;
    @Autowired private OrderAllocationRepository orderAllocationRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private PasswordResetTokenRepository tokenRepository;
    @Autowired private OrderService orderService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Warehouse mumbai, pune, bengaluru;
    private Product keyboard, monitor;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        shipmentRepository.deleteAll();
        orderAllocationRepository.deleteAll();
        orderRepository.deleteAll();
        transferRepository.deleteAll();
        movementRepository.deleteAll();
        inventoryRepository.deleteAll();
        tokenRepository.deleteAll();
        notificationRepository.deleteAll();
        auditLogRepository.deleteAll();
        userRepository.deleteAll();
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
                "ELEC-KB-01", "Mechanical Keyboard Pro", "Wireless keyboard",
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

        userRepository.save(new User(
                "admin@test.com", passwordEncoder.encode("StrongPass!1"),
                "Test Admin", null, Role.SUPER_ADMIN, AccountStatus.ACTIVE));
        adminToken = loginAndGetToken("admin@test.com", "StrongPass!1");
    }

    @Test
    @DisplayName("Full 10-step enterprise workflow: RBAC, stock update, order, pick, pack, dispatch, track, deliver, analytics")
    void fullEnterpriseWorkflowEndToEnd() throws Exception {
        // 1. Admin creates a warehouse manager assigned ONLY to WH-PNQ
        CreateUserRequest mgrReq = new CreateUserRequest(
                "mgr.pune@test.com", "MgrPass!123", "Pune Manager", "+91 90000 00001",
                Role.WAREHOUSE_MANAGER, Set.of(pune.getId()));
        mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mgrReq)))
                .andExpect(status().isCreated());

        String puneMgrToken = loginAndGetToken("mgr.pune@test.com", "MgrPass!123");

        // 2. Pune manager CAN adjust WH-PNQ stock, but CANNOT touch WH-MUM (403 Forbidden)
        InventoryAdjustmentRequest okAdj = new InventoryAdjustmentRequest(
                pune.getId(), keyboard.getId(), MovementType.RECEIPT, 4, "Restock shipment", "BATCH-01", null);
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + puneMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(okAdj)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityAvailable").value(10));

        InventoryAdjustmentRequest forbiddenAdj = new InventoryAdjustmentRequest(
                mumbai.getId(), keyboard.getId(), MovementType.RECEIPT, 5, "Unauthorized", null, null);
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + puneMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(forbiddenAdj)))
                .andExpect(status().isForbidden());

        // 3. Customer registers & places an order
        RegisterRequest regReq = new RegisterRequest(
                "Priya Customer", "priya@test.com", "CustPass!123", "+91 98000 11111", Role.CUSTOMER);
        String regBody = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String customerToken = objectMapper.readTree(regBody).get("accessToken").asText();

        PlaceOrderRequest orderReq = new PlaceOrderRequest(
                "Priya Customer", "priya@test.com", "44 Bandra West, Mumbai",
                List.of(new OrderItemRequest(keyboard.getId(), 2)));
        String orderBody = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allocatedWarehouseCode").value("WH-PNQ"))
                .andExpect(jsonPath("$.status").value("ALLOCATED"))
                .andReturn().getResponse().getContentAsString();
        OrderResponse placed = objectMapper.readValue(orderBody, OrderResponse.class);

        // Customer cannot start picking (403) or view internal allocation scores/costs (403)
        mockMvc.perform(post("/api/orders/{id}/start-picking", placed.id())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/allocation/preview")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + keyboard.getId() + ",\"quantity\":1}]}"))
                .andExpect(status().isForbidden());

        // Customer order response must redact internal allocation score & per-warehouse split costs
        assertNull(placed.allocationScore());
        assertTrue(placed.allocations().isEmpty());

        // Internal staff CAN call allocation preview and see full scoring details
        mockMvc.perform(post("/api/allocation/preview")
                        .header("Authorization", "Bearer " + puneMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + keyboard.getId() + ",\"quantity\":1}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedWarehouseCode").isNotEmpty())
                .andExpect(jsonPath("$.selectedScore").exists());

        // Non-dev profile must NOT permit anonymous access to /h2-console/**
        mockMvc.perform(get("/h2-console/"))
                .andExpect(status().isUnauthorized());

        // 4. Pune manager picks, packs & dispatches the order
        mockMvc.perform(post("/api/orders/{id}/start-picking", placed.id())
                        .header("Authorization", "Bearer " + puneMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PICKING"));

        mockMvc.perform(post("/api/orders/{id}/pack", placed.id())
                        .header("Authorization", "Bearer " + puneMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKED"));

        DispatchOrderRequest dispatchReq = new DispatchOrderRequest(
                "BlueDart Express", "BD-998877", LocalDate.now().plusDays(2), "Left Pune dock");
        mockMvc.perform(post("/api/orders/{id}/dispatch", placed.id())
                        .header("Authorization", "Bearer " + puneMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dispatchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        // 5. Customer tracks shipment
        String shipBody = mockMvc.perform(get("/api/shipments/track/BD-998877")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.carrier").value("BlueDart Express"))
                .andReturn().getResponse().getContentAsString();
        Long shipmentId = objectMapper.readTree(shipBody).get("id").asLong();

        // 6. Pune manager confirms delivery
        UpdateShipmentStatusRequest deliverReq = new UpdateShipmentStatusRequest(
                ShipmentStatus.DELIVERED, LocalDate.now(), "Signed by recipient");
        mockMvc.perform(post("/api/shipments/{id}/status", shipmentId)
                        .header("Authorization", "Bearer " + puneMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deliverReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        // 7. Customer requests return -> Admin approves & stock restored
        mockMvc.perform(post("/api/orders/{id}/request-return", placed.id())
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Ordered wrong layout\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURN_REQUESTED"));

        mockMvc.perform(post("/api/orders/{id}/process-return", placed.id())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approve\":true,\"note\":\"Restocked in good condition\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.refundStatus").value("REFUNDED"));

        // 8. Verify analytics reflects real order data & movement ledger exists
        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrders").value(1));

        mockMvc.perform(get("/api/inventory/movements")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));
    }

    @Test
    @DisplayName("Rejects invalid credentials and unauthenticated access to protected endpoints")
    void enforcesAuthentication() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@test.com\",\"password\":\"WrongPassword\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Stock transfer workflow moves inventory from source available to destination incoming then available")
    void stockTransferLifecycleWorks() throws Exception {
        CreateTransferRequest createReq = new CreateTransferRequest(
                bengaluru.getId(), pune.getId(), monitor.getId(), 5, "Rebalance display stock");
        String body = mockMvc.perform(post("/api/transfers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andReturn().getResponse().getContentAsString();
        Long transferId = objectMapper.readTree(body).get("id").asLong();

        mockMvc.perform(post("/api/transfers/{id}/approve", transferId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/transfers/{id}/dispatch", transferId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPATCHED"));

        Inventory pnqInTransit = inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), monitor.getId()).orElseThrow();
        assertEquals(5, pnqInTransit.getQuantityIncoming());
        assertEquals(2, pnqInTransit.getQuantityAvailable());

        mockMvc.perform(post("/api/transfers/{id}/receive", transferId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        Inventory pnqReceived = inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), monitor.getId()).orElseThrow();
        assertEquals(0, pnqReceived.getQuantityIncoming());
        assertEquals(7, pnqReceived.getQuantityAvailable());
    }

    @Test
    @DisplayName("Prevents overselling when multiple concurrent orders compete for limited stock")
    void preventsOversellingUnderConcurrency() throws Exception {
        Inventory mumInv = inventoryRepository.findByWarehouseIdAndProductId(mumbai.getId(), monitor.getId()).orElseThrow();
        mumInv.setQuantityAvailable(0);
        Inventory pnqInv = inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), monitor.getId()).orElseThrow();
        pnqInv.setQuantityAvailable(0);
        Inventory blrInv = inventoryRepository.findByWarehouseIdAndProductId(bengaluru.getId(), monitor.getId()).orElseThrow();
        blrInv.setQuantityAvailable(3);
        inventoryRepository.saveAll(List.of(mumInv, pnqInv, blrInv));

        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < 8; i++) {
            final int idx = i;
            futures.add(executor.submit(() -> {
                try {
                    latch.await();
                    orderService.placeOrder(new PlaceOrderRequest(
                            "Buyer " + idx, "buyer" + idx + "@test.com", "Addr " + idx,
                            List.of(new OrderItemRequest(monitor.getId(), 1))));
                    success.incrementAndGet();
                } catch (InsufficientInventoryException ex) {
                    failed.incrementAndGet();
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }));
        }
        latch.countDown();
        for (Future<?> f : futures) f.get(15, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(3, success.get());
        assertEquals(5, failed.get());
    }

    @Test
    @DisplayName("Prevents duplicate stock restoration when concurrent cancel requests arrive")
    void preventsDuplicateCancellationUnderConcurrency() throws Exception {
        OrderResponse placed = orderService.placeOrder(new PlaceOrderRequest(
                "Meera Patel", "meera@test.com", "90 FC Road, Pune",
                List.of(new OrderItemRequest(keyboard.getId(), 2))));

        ExecutorService executor = Executors.newFixedThreadPool(4);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger cancelled = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            futures.add(executor.submit(() -> {
                try {
                    latch.await();
                    orderService.cancelOrder(placed.id(), "Concurrent cancel");
                    cancelled.incrementAndGet();
                } catch (InvalidOrderStateException ex) {
                    conflict.incrementAndGet();
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }));
        }
        latch.countDown();
        for (Future<?> f : futures) f.get(15, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(1, cancelled.get());
        assertEquals(3, conflict.get());

        Inventory restored = inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow();
        assertEquals(6, restored.getQuantityAvailable());
        assertEquals(0, restored.getQuantityReserved());
    }

    @Test
    @DisplayName("Customer order placement reserves stock, records allocation/ledger/audit, and appears in My Orders")
    void customerOrderPersistsReservesStockAndAppearsInMyOrders() throws Exception {
        RegisterRequest regReq = new RegisterRequest(
                "Aarav Customer", "aarav.buyer@test.com", "BuyerPass!123", "+91 98000 22222", Role.CUSTOMER);
        String regBody = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String customerToken = objectMapper.readTree(regBody).get("accessToken").asText();

        PlaceOrderRequest orderReq = new PlaceOrderRequest(
                "Aarav Customer", "aarav.buyer@test.com", "22 Indiranagar, Bengaluru 560038",
                List.of(new OrderItemRequest(keyboard.getId(), 2)), PaymentMethod.CASH_ON_DELIVERY);
        String orderBody = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(orderReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ALLOCATED"))
                .andExpect(jsonPath("$.paymentMethod").value("CASH_ON_DELIVERY"))
                .andExpect(jsonPath("$.paymentStatus").value("COD_PENDING"))
                .andReturn().getResponse().getContentAsString();
        OrderResponse placed = objectMapper.readValue(orderBody, OrderResponse.class);

        // Verify persisted order, allocation record, stock reservation, movement ledger & audit log
        assertTrue(orderRepository.findById(placed.id()).isPresent());
        assertEquals(1, orderAllocationRepository.findByOrderId(placed.id()).size());
        Inventory reservedInv = inventoryRepository
                .findByWarehouseIdAndProductId(placed.allocatedWarehouseId(), keyboard.getId())
                .orElseThrow();
        assertEquals(2, reservedInv.getQuantityReserved());
        assertTrue(movementRepository.findAll().stream()
                .anyMatch(m -> m.getMovementType() == MovementType.RESERVATION
                        && String.valueOf(placed.id()).equals(m.getReferenceId())));
        assertTrue(auditLogRepository.findAll().stream()
                .anyMatch(a -> "ORDER_PLACED".equals(a.getAction())
                        && String.valueOf(placed.id()).equals(a.getEntityId())));

        // Verify order is immediately visible in the customer's My Orders endpoint
        mockMvc.perform(get("/api/orders")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].orderNumber").value(placed.orderNumber()));
    }

    @Test
    @DisplayName("V6 status check constraint accepts all OrderStatus values plus legacy SHIPPED and rejects invalid values")
    void statusCheckConstraintSupportsFullLifecycleAndLegacyShipped() {
        OrderResponse placed = orderService.placeOrder(new PlaceOrderRequest(
                "Lifecycle Check", "lifecycle@test.com", "10 MG Road, Pune",
                List.of(new OrderItemRequest(keyboard.getId(), 1))));

        try {
            // Every OrderStatus enum value must be accepted by customer_orders_status_check
            for (OrderStatus status : OrderStatus.values()) {
                jdbcTemplate.update("UPDATE customer_orders SET status = ? WHERE id = ?", status.name(), placed.id());
                String persisted = jdbcTemplate.queryForObject(
                        "SELECT status FROM customer_orders WHERE id = ?", String.class, placed.id());
                assertEquals(status.name(), persisted);
            }

            // Legacy V1 status must remain valid for backward compatibility
            jdbcTemplate.update("UPDATE customer_orders SET status = ? WHERE id = ?", "SHIPPED", placed.id());
            assertEquals("SHIPPED", jdbcTemplate.queryForObject(
                    "SELECT status FROM customer_orders WHERE id = ?", String.class, placed.id()));

            // Invalid status must be rejected by the check constraint
            assertThrows(DataIntegrityViolationException.class, () ->
                    jdbcTemplate.update("UPDATE customer_orders SET status = ? WHERE id = ?", "INVALID_STATUS", placed.id()));
        } finally {
            // Restore valid enum status so subsequent tests can cleanly delete via JPA
            jdbcTemplate.update("UPDATE customer_orders SET status = 'ALLOCATED' WHERE id = ?", placed.id());
        }
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("accessToken").asText();
    }
}
