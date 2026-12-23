package com.fulfilliq.repository;

import com.fulfilliq.entity.InventoryMovement;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<InventoryMovement> findTop200ByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<InventoryMovement> findTop200ByWarehouseIdOrderByCreatedAtDesc(Long warehouseId);

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<InventoryMovement> findTop200ByProductIdOrderByCreatedAtDesc(Long productId);

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<InventoryMovement> findTop200ByWarehouseIdAndProductIdOrderByCreatedAtDesc(Long warehouseId, Long productId);
}
