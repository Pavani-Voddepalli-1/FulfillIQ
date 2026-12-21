package com.fulfilliq.config;

import com.fulfilliq.entity.Inventory;
import com.fulfilliq.entity.Product;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.repository.InventoryRepository;
import com.fulfilliq.repository.ProductRepository;
import com.fulfilliq.repository.WarehouseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Populates realistic sample data for three warehouses on initial startup.
 * Skips seeding if warehouses already exist, so restarts never duplicate data.
 * Disable with SEED_DATA_ENABLED=false.
 */
@Component
@ConditionalOnProperty(name = "fulfilliq.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;

    public DataSeeder(WarehouseRepository warehouseRepository,
                      ProductRepository productRepository,
                      InventoryRepository inventoryRepository) {
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (warehouseRepository.count() > 0) {
            log.info("Sample data already present ({} warehouses). Skipping seeding.", warehouseRepository.count());
            return;
        }

        Warehouse mumbai = new Warehouse(
                "WH-MUM", "Mumbai West Hub", "Mumbai", "Maharashtra", "India",
                new BigDecimal("18.50"), new BigDecimal("65.00"), true
        );
        Warehouse pune = new Warehouse(
                "WH-PNQ", "Pune Central Depot", "Pune", "Maharashtra", "India",
                new BigDecimal("145.00"), new BigDecimal("40.00"), true
        );
        Warehouse bengaluru = new Warehouse(
                "WH-BLR", "Bengaluru South FC", "Bengaluru", "Karnataka", "India",
                new BigDecimal("980.00"), new BigDecimal("28.00"), true
        );
        warehouseRepository.saveAll(List.of(mumbai, pune, bengaluru));

        Product keyboard = new Product(
                "ELEC-KB-01", "Mechanical Keyboard Pro",
                "Tactile wireless mechanical keyboard with aluminium frame",
                new BigDecimal("4299.00"), true
        );
        Product mouse = new Product(
                "ELEC-MS-02", "Ergonomic Wireless Mouse",
                "Rechargeable vertical ergonomic mouse with multi-device Bluetooth",
                new BigDecimal("1899.00"), true
        );
        Product headset = new Product(
                "ELEC-HD-03", "Noise-Cancelling Headset",
                "Over-ear ANC headset with dual-mic conferencing support",
                new BigDecimal("6499.00"), true
        );
        Product monitor = new Product(
                "ELEC-MN-04", "27-inch QHD Monitor",
                "IPS 2560x1440 monitor with USB-C power delivery",
                new BigDecimal("18999.00"), true
        );
        Product hub = new Product(
                "ACC-HUB-05", "USB-C Multiport Hub",
                "7-in-1 USB-C hub with HDMI, Gigabit Ethernet, and PD passthrough",
                new BigDecimal("2499.00"), true
        );
        productRepository.saveAll(List.of(keyboard, mouse, headset, monitor, hub));

        // Varied stock across warehouses so allocation decisions and fallback scenarios are easy to observe:
        // - Standard small orders: WH-PNQ wins on balanced distance (0.40) + cost (0.60) score
        // - Larger keyboard order (e.g., 10 units): WH-PNQ lacks stock, so WH-BLR or WH-MUM is chosen
        // - Monitor order of 5 units: Only WH-BLR has 5+ units
        List<Inventory> inventories = List.of(
                // Mumbai West Hub (nearest, highest cost)
                new Inventory(mumbai, keyboard, 12),
                new Inventory(mumbai, mouse, 25),
                new Inventory(mumbai, headset, 8),
                new Inventory(mumbai, monitor, 3),
                new Inventory(mumbai, hub, 30),

                // Pune Central Depot (balanced distance & cost)
                new Inventory(pune, keyboard, 6),
                new Inventory(pune, mouse, 18),
                new Inventory(pune, headset, 10),
                new Inventory(pune, monitor, 2),
                new Inventory(pune, hub, 20),

                // Bengaluru South FC (farthest, lowest cost)
                new Inventory(bengaluru, keyboard, 35),
                new Inventory(bengaluru, mouse, 50),
                new Inventory(bengaluru, headset, 22),
                new Inventory(bengaluru, monitor, 15),
                new Inventory(bengaluru, hub, 45)
        );
        inventoryRepository.saveAll(inventories);

        log.info("Seeded {} warehouses, {} products, and {} inventory records.",
                3, 5, inventories.size());
    }
}
