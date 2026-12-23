package com.fulfilliq.repository;

import com.fulfilliq.entity.Shipment;
import com.fulfilliq.entity.ShipmentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    @EntityGraph(attributePaths = {"order", "warehouse"})
    List<Shipment> findAllByOrderByDispatchedAtDesc();

    @EntityGraph(attributePaths = {"order", "warehouse"})
    List<Shipment> findByStatusOrderByDispatchedAtDesc(ShipmentStatus status);

    @EntityGraph(attributePaths = {"order", "warehouse"})
    List<Shipment> findByOrderIdOrderByDispatchedAtDesc(Long orderId);

    @EntityGraph(attributePaths = {"order", "warehouse"})
    Optional<Shipment> findByTrackingReferenceIgnoreCase(String trackingReference);
}
