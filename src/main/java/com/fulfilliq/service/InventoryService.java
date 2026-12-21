package com.fulfilliq.service;

import com.fulfilliq.dto.InventoryResponse;
import com.fulfilliq.dto.InventoryUpsertRequest;
import com.fulfilliq.entity.Inventory;
import com.fulfilliq.entity.Product;
import com.fulfilliq.entity.Warehouse;
import com.fulfilliq.exception.ResourceNotFoundException;
import com.fulfilliq.repository.InventoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final WarehouseService warehouseService;
    private final ProductService productService;

    public InventoryService(InventoryRepository inventoryRepository,
                            WarehouseService warehouseService,
                            ProductService productService) {
        this.inventoryRepository = inventoryRepository;
        this.warehouseService = warehouseService;
        this.productService = productService;
    }

    @Transactional
    public InventoryResponse upsertInventory(InventoryUpsertRequest request) {
        Warehouse warehouse = warehouseService.findEntityById(request.warehouseId());
        Product product = productService.findEntityById(request.productId());

        Inventory inventory = inventoryRepository
                .findByWarehouseIdAndProductIdForUpdate(warehouse.getId(), product.getId())
                .orElseGet(() -> new Inventory(warehouse, product, 0));

        inventory.setQuantityAvailable(request.quantityAvailable());
        return InventoryResponse.from(inventoryRepository.save(inventory));
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventory(Long warehouseId, Long productId) {
        if (warehouseId != null && productId != null) {
            Inventory inventory = inventoryRepository.findByWarehouseIdAndProductId(warehouseId, productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Inventory record not found for warehouseId=" + warehouseId + " and productId=" + productId));
            return List.of(InventoryResponse.from(inventory));
        }
        if (warehouseId != null) {
            return getInventoryByWarehouse(warehouseId);
        }
        if (productId != null) {
            return getInventoryByProduct(productId);
        }
        return inventoryRepository.findAll().stream()
                .map(InventoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventoryByWarehouse(Long warehouseId) {
        warehouseService.findEntityById(warehouseId);
        return inventoryRepository.findByWarehouseIdOrderByProductSkuAsc(warehouseId).stream()
                .map(InventoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventoryByProduct(Long productId) {
        productService.findEntityById(productId);
        return inventoryRepository.findByProductIdOrderByWarehouseCodeAsc(productId).stream()
                .map(InventoryResponse::from)
                .toList();
    }
}
