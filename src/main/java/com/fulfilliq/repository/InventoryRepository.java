package com.fulfilliq.repository;

import com.fulfilliq.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @EntityGraph(attributePaths = {"warehouse", "product"})
    Optional<Inventory> findByWarehouseIdAndProductId(Long warehouseId, Long productId);

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<Inventory> findByWarehouseIdOrderByProductSkuAsc(Long warehouseId);

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<Inventory> findByProductIdOrderByWarehouseCodeAsc(Long productId);

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<Inventory> findByWarehouseIdInAndProductIdIn(Collection<Long> warehouseIds, Collection<Long> productIds);

    /**
     * Lightweight read projection used during warehouse evaluation so Inventory entities
     * are not cached in the persistence context before PESSIMISTIC_WRITE locking runs.
     */
    interface StockSnapshot {
        Long getWarehouseId();
        Long getProductId();
        int getQuantityAvailable();
    }

    @Query("SELECT i.warehouse.id AS warehouseId, i.product.id AS productId, i.quantityAvailable AS quantityAvailable "
            + "FROM Inventory i WHERE i.warehouse.id IN :warehouseIds AND i.product.id IN :productIds")
    List<StockSnapshot> findStockSnapshots(
            @Param("warehouseIds") Collection<Long> warehouseIds,
            @Param("productIds") Collection<Long> productIds
    );

    @Override
    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<Inventory> findAll();

    /**
     * Acquires a database-level PESSIMISTIC_WRITE lock (SELECT ... FOR UPDATE)
     * on the inventory row to prevent overselling under concurrent order requests.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.warehouse.id = :warehouseId AND i.product.id = :productId")
    Optional<Inventory> findByWarehouseIdAndProductIdForUpdate(
            @Param("warehouseId") Long warehouseId,
            @Param("productId") Long productId
    );
}
