package com.fulfilliq.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fulfilliq.dto.AuthDtos.LoginRequest;
import com.fulfilliq.dto.EnterpriseDtos.CreateTransferRequest;
import com.fulfilliq.dto.EnterpriseDtos.InventoryAdjustmentRequest;
import com.fulfilliq.dto.InventoryUpsertRequest;
import com.fulfilliq.entity.*;
import com.fulfilliq.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WarehouseRbacSecurityIntegrationTest {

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

    private Warehouse mumbai, pune, bengaluru;
    private Product keyboard;
    private User pendingStaff;

    private String adminToken;
    private String mumInvMgrToken;
    private String mumWhMgrToken;
    private String operatorToken;
    private String analystToken;
    private String customerToken;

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

        inventoryRepository.saveAll(List.of(
                new Inventory(mumbai, keyboard, 12),
                new Inventory(pune, keyboard, 6),
                new Inventory(bengaluru, keyboard, 35)
        ));

        String hash = passwordEncoder.encode("StrongPass!1");

        userRepository.save(new User("admin@rbac.test", hash, "Admin", null, Role.SUPER_ADMIN, AccountStatus.ACTIVE));

        User mumInv = new User("inv.mum@rbac.test", hash, "Mumbai Inv Mgr", null, Role.INVENTORY_MANAGER, AccountStatus.ACTIVE);
        mumInv.setAssignedWarehouses(Set.of(mumbai));
        userRepository.save(mumInv);

        User mumWh = new User("wh.mum@rbac.test", hash, "Mumbai WH Mgr", null, Role.WAREHOUSE_MANAGER, AccountStatus.ACTIVE);
        mumWh.setAssignedWarehouses(Set.of(mumbai));
        userRepository.save(mumWh);

        User op = new User("op.mum@rbac.test", hash, "Mumbai Op", null, Role.FULFILMENT_OPERATOR, AccountStatus.ACTIVE);
        op.setAssignedWarehouses(Set.of(mumbai));
        userRepository.save(op);

        userRepository.save(new User("analyst@rbac.test", hash, "Analyst", null, Role.ANALYST, AccountStatus.ACTIVE));
        userRepository.save(new User("customer@rbac.test", hash, "Customer", null, Role.CUSTOMER, AccountStatus.ACTIVE));

        pendingStaff = userRepository.save(new User(
                "pending@rbac.test", hash, "Pending Staff", null, Role.INVENTORY_MANAGER, AccountStatus.PENDING_APPROVAL));

        adminToken = login("admin@rbac.test", "StrongPass!1");
        mumInvMgrToken = login("inv.mum@rbac.test", "StrongPass!1");
        mumWhMgrToken = login("wh.mum@rbac.test", "StrongPass!1");
        operatorToken = login("op.mum@rbac.test", "StrongPass!1");
        analystToken = login("analyst@rbac.test", "StrongPass!1");
        customerToken = login("customer@rbac.test", "StrongPass!1");
    }

    @Test
    @DisplayName("Mumbai Inventory Manager can read/modify Mumbai ONLY and is blocked from Pune & Bengaluru with zero DB side effects")
    void inventoryManagerWarehouseIsolationAndDataIntegrity() throws Exception {
        // Reads
        mockMvc.perform(get("/api/inventory/warehouse/" + mumbai.getId())
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].warehouseCode").value("WH-MUM"));

        mockMvc.perform(get("/api/inventory/warehouse/" + bengaluru.getId())
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/inventory/warehouse/" + pune.getId())
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isForbidden());

        // Unfiltered list returns ONLY WH-MUM
        mockMvc.perform(get("/api/inventory").header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].warehouseCode").value("WH-MUM"));

        mockMvc.perform(get("/api/warehouses").header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].code").value("WH-MUM"));

        // Movement ledger scoped to WH-MUM
        mockMvc.perform(get("/api/inventory/movements").param("warehouseId", String.valueOf(bengaluru.getId()))
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isForbidden());

        // Unauthorized PUT /api/inventory on Bengaluru & Pune
        long ledgerBefore = movementRepository.count();
        InventoryUpsertRequest blrSet = new InventoryUpsertRequest(bengaluru.getId(), keyboard.getId(), 999);
        InventoryUpsertRequest pnqSet = new InventoryUpsertRequest(pune.getId(), keyboard.getId(), 999);

        mockMvc.perform(put("/api/inventory")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blrSet)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/inventory")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pnqSet)))
                .andExpect(status().isForbidden());

        // Unauthorized POST /api/inventory/adjust on Bengaluru & Pune
        InventoryAdjustmentRequest blrAdj = new InventoryAdjustmentRequest(
                bengaluru.getId(), keyboard.getId(), MovementType.RECEIPT, 50, "Unauthorized test", null, null);
        InventoryAdjustmentRequest pnqAdj = new InventoryAdjustmentRequest(
                pune.getId(), keyboard.getId(), MovementType.DAMAGE, 2, "Unauthorized damage", null, null);

        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blrAdj)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pnqAdj)))
                .andExpect(status().isForbidden());

        // Data integrity: zero stock change, zero ledger entries created
        assertEquals(35, inventoryRepository.findByWarehouseIdAndProductId(bengaluru.getId(), keyboard.getId()).orElseThrow().getQuantityAvailable());
        assertEquals(6, inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow().getQuantityAvailable());
        assertEquals(0, inventoryRepository.findByWarehouseIdAndProductId(pune.getId(), keyboard.getId()).orElseThrow().getQuantityDamaged());
        assertEquals(ledgerBefore, movementRepository.count());

        // Valid adjustment on assigned WH-MUM succeeds and records exactly 1 ledger entry
        InventoryAdjustmentRequest mumAdj = new InventoryAdjustmentRequest(
                mumbai.getId(), keyboard.getId(), MovementType.RECEIPT, 5, "Legitimate Mumbai receipt", "B-MUM-1", null);
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mumAdj)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityAvailable").value(17));
        assertEquals(ledgerBefore + 1, movementRepository.count());

        // Transfer involving two unassigned warehouses (PNQ -> BLR) is forbidden
        CreateTransferRequest unauthTransfer = new CreateTransferRequest(pune.getId(), bengaluru.getId(), keyboard.getId(), 2, "Unauthorized");
        mockMvc.perform(post("/api/transfers")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unauthTransfer)))
                .andExpect(status().isForbidden());
        assertEquals(0, transferRepository.count());

        // Transfer involving assigned WH-MUM succeeds to REQUEST, but Inventory Manager cannot self-approve
        CreateTransferRequest validTransfer = new CreateTransferRequest(bengaluru.getId(), mumbai.getId(), keyboard.getId(), 3, "Replenish Mumbai");
        String trBody = mockMvc.perform(post("/api/transfers")
                        .header("Authorization", "Bearer " + mumInvMgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validTransfer)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long transferId = objectMapper.readTree(trBody).get("id").asLong();

        mockMvc.perform(post("/api/transfers/" + transferId + "/approve")
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isForbidden());

        // Analytics summary scoped to WH-MUM only
        mockMvc.perform(get("/api/analytics/summary").header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warehousePerformance.length()").value(1))
                .andExpect(jsonPath("$.warehousePerformance[0].code").value("WH-MUM"));
    }

    @Test
    @DisplayName("Warehouse Manager accesses assigned hub only; Admin accesses platform-wide operations")
    void warehouseManagerAndAdminAccess() throws Exception {
        mockMvc.perform(get("/api/warehouses/" + mumbai.getId()).header("Authorization", "Bearer " + mumWhMgrToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/warehouses/" + pune.getId()).header("Authorization", "Bearer " + mumWhMgrToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/warehouses/" + bengaluru.getId()).header("Authorization", "Bearer " + mumWhMgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/warehouses").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mockMvc.perform(get("/api/inventory").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    @DisplayName("Pending Approvals and platform administration strictly reject all non-admin roles")
    void administrativeAuthorizationStrictlyEnforced() throws Exception {
        // Inventory Manager blocked from Pending Approvals & approval endpoint
        mockMvc.perform(get("/api/admin/users").param("status", "PENDING_APPROVAL")
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/users/" + pendingStaff.getId() + "/approve")
                        .header("Authorization", "Bearer " + mumInvMgrToken))
                .andExpect(status().isForbidden());

        // Warehouse Manager blocked from user administration
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + mumWhMgrToken))
                .andExpect(status().isForbidden());

        // Fulfilment Operator blocked from platform administration & inventory adjustment
        mockMvc.perform(get("/api/admin/users/summary").header("Authorization", "Bearer " + operatorToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InventoryAdjustmentRequest(mumbai.getId(), keyboard.getId(), MovementType.RECEIPT, 1, "Nope", null, null))))
                .andExpect(status().isForbidden());

        // Business Analyst can read analytics but cannot modify inventory
        mockMvc.perform(get("/api/analytics/summary").header("Authorization", "Bearer " + analystToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + analystToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InventoryAdjustmentRequest(mumbai.getId(), keyboard.getId(), MovementType.RECEIPT, 1, "Nope", null, null))))
                .andExpect(status().isForbidden());

        // Customer blocked from internal inventory & admin
        mockMvc.perform(get("/api/inventory").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/inventory/adjust")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new InventoryAdjustmentRequest(mumbai.getId(), keyboard.getId(), MovementType.RECEIPT, 1, "Nope", null, null))))
                .andExpect(status().isForbidden());

        // Admin accesses Pending Approvals and approves staff cleanly
        mockMvc.perform(get("/api/admin/users").param("status", "PENDING_APPROVAL")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/api/admin/users/" + pendingStaff.getId() + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"warehouseIds\":[" + pune.getId() + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    private String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("accessToken").asText();
    }
}
