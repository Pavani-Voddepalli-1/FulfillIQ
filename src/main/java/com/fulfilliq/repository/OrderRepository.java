package com.fulfilliq.repository;

import com.fulfilliq.entity.Order;
import com.fulfilliq.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = {"allocatedWarehouse", "items", "items.product"})
    Optional<Order> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"allocatedWarehouse", "items", "items.product"})
    Optional<Order> findWithDetailsByOrderNumberIgnoreCase(String orderNumber);

    @EntityGraph(attributePaths = {"allocatedWarehouse", "items", "items.product"})
    List<Order> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"allocatedWarehouse", "items", "items.product"})
    List<Order> findByStatusOrderByCreatedAtDesc(OrderStatus status);

    @EntityGraph(attributePaths = {"allocatedWarehouse", "items", "items.product"})
    List<Order> findByCustomerEmailIgnoreCaseOrderByCreatedAtDesc(String customerEmail);

    @EntityGraph(attributePaths = {"allocatedWarehouse", "items", "items.product"})
    List<Order> findByCustomerEmailIgnoreCaseAndStatusOrderByCreatedAtDesc(String customerEmail, OrderStatus status);

    /**
     * Acquires a PESSIMISTIC_WRITE lock on the order row during cancellation
     * so two simultaneous cancel requests cannot both restore inventory.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);
}
