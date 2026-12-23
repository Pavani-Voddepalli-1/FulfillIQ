package com.fulfilliq.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "inventory_movements", indexes = {
        @Index(name = "idx_mov_wh_prod", columnList = "warehouse_id, product_id"),
        @Index(name = "idx_mov_created", columnList = "created_at")
})
public class InventoryMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 32)
    private MovementType movementType;

    @Column(name = "quantity_change", nullable = false)
    private int quantityChange;

    @Column(name = "available_before", nullable = false)
    private int availableBefore;

    @Column(name = "available_after", nullable = false)
    private int availableAfter;

    @Column(name = "reserved_before", nullable = false)
    private int reservedBefore;

    @Column(name = "reserved_after", nullable = false)
    private int reservedAfter;

    @Column(nullable = false, length = 300)
    private String reason;

    @Column(name = "reference_type", length = 40)
    private String referenceType;

    @Column(name = "reference_id", length = 64)
    private String referenceId;

    @Column(name = "actor_email", length = 150)
    private String actorEmail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public InventoryMovement() {}

    public InventoryMovement(Warehouse warehouse, Product product, MovementType movementType,
                             int quantityChange, int availableBefore, int availableAfter,
                             int reservedBefore, int reservedAfter, String reason,
                             String referenceType, String referenceId, String actorEmail) {
        this.warehouse = warehouse;
        this.product = product;
        this.movementType = movementType;
        this.quantityChange = quantityChange;
        this.availableBefore = availableBefore;
        this.availableAfter = availableAfter;
        this.reservedBefore = reservedBefore;
        this.reservedAfter = reservedAfter;
        this.reason = reason;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.actorEmail = actorEmail;
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Warehouse getWarehouse() { return warehouse; }
    public Product getProduct() { return product; }
    public MovementType getMovementType() { return movementType; }
    public int getQuantityChange() { return quantityChange; }
    public int getAvailableBefore() { return availableBefore; }
    public int getAvailableAfter() { return availableAfter; }
    public int getReservedBefore() { return reservedBefore; }
    public int getReservedAfter() { return reservedAfter; }
    public String getReason() { return reason; }
    public String getReferenceType() { return referenceType; }
    public String getReferenceId() { return referenceId; }
    public String getActorEmail() { return actorEmail; }
    public Instant getCreatedAt() { return createdAt; }
}
