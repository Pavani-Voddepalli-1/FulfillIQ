package com.fulfilliq.repository;

import com.fulfilliq.entity.OrderAllocation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrderAllocationRepository extends JpaRepository<OrderAllocation, Long> {

    @EntityGraph(attributePaths = {"warehouse", "product"})
    List<OrderAllocation> findByOrderId(Long orderId);
}
