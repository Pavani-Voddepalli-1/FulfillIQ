package com.fulfilliq.config;

import com.fulfilliq.entity.*;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.ProductRepository;
import com.fulfilliq.repository.UserRepository;
import com.fulfilliq.repository.WarehouseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Seeds sample fulfilment hubs, products, inventory, and (when enabled) demo role accounts.
 * Safely enriches existing records if new enterprise columns are still null.
 */
@Component
@ConditionalOnProperty(name = "fulfilliq.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean demoUsersEnabled;
    private final String demoPassword;

    public DataSeeder(WarehouseRepository warehouseRepository,
                      ProductRepository productRepository,
                      InventoryRepository inventoryRepository,
                      UserRepository userRepository,
                      PasswordEncoder passwordEncoder,
                      @Value("${fulfilliq.seed.demo-users-enabled:true}") boolean demoUsersEnabled,
                      @Value("${DEMO_USER_PASSWORD:FulfillIQ@2026}") String demoPassword) {
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoUsersEnabled = demoUsersEnabled;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedOrEnrichCatalog();
        if (demoUsersEnabled) {
            seedDemoUsers();
        }
    }

    private void seedOrEnrichCatalog() {
        if (warehouseRepository.count() == 0) {
            Warehouse mumbai = new Warehouse(
                    "WH-MUM", "Mumbai West Hub", "Mumbai", "Maharashtra", "India",
                    new BigDecimal("18.50"), new BigDecimal("65.00"), true);
            enrichWarehouse(mumbai, "Plot 14, Andheri Industrial Estate, Mumbai 400053",
                    "19.113645", "72.869734", 400, "Mon–Sat, 06:00–22:00 IST",
                    "Mumbai Metropolitan, Thane, Navi Mumbai", "14.00",
                    "/assets/warehouse-mumbai.jpg",
                    "/assets/warehouse-mumbai.jpg,/assets/fulfilment-aisle.jpg");

            Warehouse pune = new Warehouse(
                    "WH-PNQ", "Pune Central Depot", "Pune", "Maharashtra", "India",
                    new BigDecimal("145.00"), new BigDecimal("40.00"), true);
            enrichWarehouse(pune, "Sector 9, Chakan Logistics Park, Pune 410501",
                    "18.760560", "73.863570", 500, "Mon–Sat, 07:00–21:00 IST",
                    "Pune, Nashik, Satara, Western Maharashtra", "18.00",
                    "/assets/warehouse-pune.jpg",
                    "/assets/warehouse-pune.jpg,/assets/fulfilment-aisle.jpg");

            Warehouse bengaluru = new Warehouse(
                    "WH-BLR", "Bengaluru South FC", "Bengaluru", "Karnataka", "India",
                    new BigDecimal("980.00"), new BigDecimal("28.00"), true);
            enrichWarehouse(bengaluru, "Phase 2, Electronic City Freight Zone, Bengaluru 560100",
                    "12.845619", "77.660187", 800, "Mon–Sun, 06:00–23:00 IST",
                    "Bengaluru, Mysuru, Chennai, Hyderabad", "26.00",
                    "/assets/warehouse-bengaluru.jpg",
                    "/assets/warehouse-bengaluru.jpg,/assets/fulfilment-aisle.jpg");

            warehouseRepository.saveAll(List.of(mumbai, pune, bengaluru));

            Product keyboard = createProduct("ELEC-KB-01", "Mechanical Keyboard Pro",
                    "Tactile wireless mechanical keyboard with aluminium frame", "4299.00",
                    "Peripherals", "/assets/product-keyboard.jpg", 12, 6, 4);
            Product mouse = createProduct("ELEC-MS-02", "Ergonomic Wireless Mouse",
                    "Rechargeable vertical ergonomic mouse with multi-device Bluetooth", "1899.00",
                    "Peripherals", "/assets/product-mouse.jpg", 15, 8, 4);
            Product headset = createProduct("ELEC-HD-03", "Noise-Cancelling Headset",
                    "Over-ear ANC headset with dual-mic conferencing support", "6499.00",
                    "Audio", "/assets/product-headset.jpg", 10, 5, 5);
            Product monitor = createProduct("ELEC-MN-04", "27-inch QHD Monitor",
                    "IPS 2560x1440 monitor with USB-C power delivery", "18999.00",
                    "Displays", "/assets/product-monitor.jpg", 8, 4, 7);
            Product hub = createProduct("ACC-HUB-05", "USB-C Multiport Hub",
                    "7-in-1 USB-C hub with HDMI, Gigabit Ethernet, and PD passthrough", "2499.00",
                    "Accessories", "/assets/product-hub.jpg", 14, 7, 3);
            productRepository.saveAll(List.of(keyboard, mouse, headset, monitor, hub));

            List<Inventory> inventories = List.of(
                    new Inventory(mumbai, keyboard, 12),
                    new Inventory(mumbai, mouse, 25),
                    new Inventory(mumbai, headset, 8),
                    new Inventory(mumbai, monitor, 3),
                    new Inventory(mumbai, hub, 30),

                    new Inventory(pune, keyboard, 6),
                    new Inventory(pune, mouse, 18),
                    new Inventory(pune, headset, 10),
                    new Inventory(pune, monitor, 2),
                    new Inventory(pune, hub, 20),

                    new Inventory(bengaluru, keyboard, 35),
                    new Inventory(bengaluru, mouse, 50),
                    new Inventory(bengaluru, headset, 22),
                    new Inventory(bengaluru, monitor, 15),
                    new Inventory(bengaluru, hub, 45)
            );
            inventoryRepository.saveAll(inventories);
            log.info("Seeded {} warehouses, {} products, and {} inventory records.", 3, 5, inventories.size());
        } else {
            // Non-destructively backfill new enterprise columns on existing Neon/local records
            warehouseRepository.findByCodeIgnoreCase("WH-MUM").ifPresent(w -> {
                if (w.getLatitude() == null) {
                    enrichWarehouse(w, "Plot 14, Andheri Industrial Estate, Mumbai 400053",
                            "19.113645", "72.869734", 400, "Mon–Sat, 06:00–22:00 IST",
                            "Mumbai Metropolitan, Thane, Navi Mumbai", "14.00",
                            "/assets/warehouse-mumbai.jpg",
                            "/assets/warehouse-mumbai.jpg,/assets/fulfilment-aisle.jpg");
                    warehouseRepository.save(w);
                }
            });
            warehouseRepository.findByCodeIgnoreCase("WH-PNQ").ifPresent(w -> {
                if (w.getLatitude() == null) {
                    enrichWarehouse(w, "Sector 9, Chakan Logistics Park, Pune 410501",
                            "18.760560", "73.863570", 500, "Mon–Sat, 07:00–21:00 IST",
                            "Pune, Nashik, Satara, Western Maharashtra", "18.00",
                            "/assets/warehouse-pune.jpg",
                            "/assets/warehouse-pune.jpg,/assets/fulfilment-aisle.jpg");
                    warehouseRepository.save(w);
                }
            });
            warehouseRepository.findByCodeIgnoreCase("WH-BLR").ifPresent(w -> {
                if (w.getLatitude() == null) {
                    enrichWarehouse(w, "Phase 2, Electronic City Freight Zone, Bengaluru 560100",
                            "12.845619", "77.660187", 800, "Mon–Sun, 06:00–23:00 IST",
                            "Bengaluru, Mysuru, Chennai, Hyderabad", "26.00",
                            "/assets/warehouse-bengaluru.jpg",
                            "/assets/warehouse-bengaluru.jpg,/assets/fulfilment-aisle.jpg");
                    warehouseRepository.save(w);
                }
            });

            // Non-destructively backfill missing product images on existing databases
            productRepository.findAll().forEach(p -> {
                if (p.getImageUrl() == null || p.getImageUrl().isBlank()) {
                    String resolved = resolveDefaultProductImage(p.getSku(), p.getName());
                    if (resolved != null) {
                        p.setImageUrl(resolved);
                        productRepository.save(p);
                    }
                }
            });
        }
    }

    private String resolveDefaultProductImage(String sku, String name) {
        String s = sku == null ? "" : sku.trim().toLowerCase();
        String n = name == null ? "" : name.trim().toLowerCase();
        if (s.equals("elec-kb-01") || n.contains("keyboard") || s.contains("keyboard")) {
            return "/assets/product-keyboard.jpg";
        }
        if (s.equals("elec-ms-02") || n.contains("mouse") || s.contains("mouse")) {
            return "/assets/product-mouse.jpg";
        }
        if (s.equals("elec-hd-03") || n.contains("headset") || n.contains("headphone") || s.contains("headset")) {
            return "/assets/product-headset.jpg";
        }
        if (s.equals("elec-mn-04") || n.contains("monitor") || n.contains("display") || s.contains("monitor")) {
            return "/assets/product-monitor.jpg";
        }
        if (s.equals("acc-hub-05") || n.contains("hub") || s.contains("hub")) {
            return "/assets/product-hub.jpg";
        }
        if (n.contains("laptop") || s.contains("laptop")) {
            return "/assets/product-laptop.jpg";
        }
        return null;
    }

    private void seedDemoUsers() {
        Warehouse mumbai = warehouseRepository.findByCodeIgnoreCase("WH-MUM").orElse(null);
        Warehouse pune = warehouseRepository.findByCodeIgnoreCase("WH-PNQ").orElse(null);

        ensureUser("admin@fulfilliq.com", "Ananya Deshmukh", "+91 98200 10001", Role.SUPER_ADMIN, Set.of());
        ensureUser("ops@fulfilliq.com", "Vikram Kulkarni", "+91 98200 10002", Role.OPERATIONS_MANAGER, Set.of());
        ensureUser("mumbai.mgr@fulfilliq.com", "Meera Iyer", "+91 98200 10003", Role.WAREHOUSE_MANAGER,
                mumbai != null ? Set.of(mumbai) : Set.of());
        ensureUser("pune.mgr@fulfilliq.com", "Siddharth Joshi", "+91 98200 10004", Role.WAREHOUSE_MANAGER,
                pune != null ? Set.of(pune) : Set.of());
        ensureUser("inventory@fulfilliq.com", "Kavita Rao", "+91 98200 10005", Role.INVENTORY_MANAGER, Set.of());
        ensureUser("operator@fulfilliq.com", "Arjun Mehta", "+91 98200 10006", Role.FULFILMENT_OPERATOR,
                pune != null ? Set.of(pune) : Set.of());
        ensureUser("analyst@fulfilliq.com", "Neha Verma", "+91 98200 10007", Role.ANALYST, Set.of());
        ensureUser("customer@fulfilliq.com", "Priya Nair", "+91 98200 10008", Role.CUSTOMER, Set.of());
    }

    private void ensureUser(String email, String name, String phone, Role role, Set<Warehouse> warehouses) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        User user = new User(email, passwordEncoder.encode(demoPassword), name, phone, role, AccountStatus.ACTIVE);
        user.setAssignedWarehouses(warehouses);
        userRepository.save(user);
    }

    private void enrichWarehouse(Warehouse w, String address, String lat, String lng, int capacity,
                                 String hours, String serviceAreas, String avgHours, String img, String gallery) {
        w.setAddress(address);
        w.setLatitude(new BigDecimal(lat));
        w.setLongitude(new BigDecimal(lng));
        w.setCapacityUnits(capacity);
        w.setStatus(WarehouseStatus.ACTIVE);
        w.setOperatingHours(hours);
        w.setServiceAreas(serviceAreas);
        w.setAvgFulfilmentHours(new BigDecimal(avgHours));
        w.setImageUrl(img);
        w.setGalleryUrls(gallery);
    }

    private Product createProduct(String sku, String name, String desc, String price,
                                  String category, String img, int reorderPoint, int safetyStock, int leadDays) {
        Product p = new Product(sku, name, desc, new BigDecimal(price), true);
        p.setCategory(category);
        p.setImageUrl(img);
        p.setReorderPoint(reorderPoint);
        p.setSafetyStock(safetyStock);
        p.setLeadTimeDays(leadDays);
        return p;
    }
}
