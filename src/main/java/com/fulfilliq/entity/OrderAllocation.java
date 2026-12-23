package com.fulfilliq.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "order_allocations", indexes = {
        @Index(name = "idx_oa_order", columnList = "order_id")
})
public class OrderAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "allocation_score", nullable = false, precision = 10, scale = 4)
    private BigDecimal allocationScore;

    @Column(name = "fulfilment_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal fulfilmentCost;

    @Column(length = 400)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public OrderAllocation() {}

    public OrderAllocation(Order order, Warehouse warehouse, Product product, int quantity,
                           BigDecimal allocationScore, BigDecimal fulfilmentCost, String reason) {
        this.order = order;
        this.warehouse = warehouse;
        this.product = product;
        this.quantity = quantity;
        this.allocationScore = allocationScore;
        this.fulfilmentCost = fulfilmentCost;
        this.reason = reason;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Order getOrder() { return order; }
    public Warehouse getWarehouse() { return warehouse; }
    public Product getProduct() { return product; }
    public int getQuantity() { return quantity; }
    public BigDecimal getAllocationScore() { return allocationScore; }
    public BigDecimal getFulfilmentCost() { return fulfilmentCost; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
