package com.fulfilliq.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "warehouses", indexes = {
        @Index(name = "idx_warehouse_code", columnList = "code", unique = true),
        @Index(name = "idx_warehouse_active", columnList = "active")
})
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(nullable = false, length = 80)
    private String state;

    @Column(nullable = false, length = 80)
    private String country;

    @Column(name = "distance_km", nullable = false, precision = 10, scale = 2)
    private BigDecimal distanceKm;

    @Column(name = "fulfilment_cost", nullable = false, precision = 12, scale = 2)
    private BigDecimal fulfilmentCost;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 300)
    private String address;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "capacity_units", nullable = false)
    private int capacityUnits = 500;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private WarehouseStatus status = WarehouseStatus.ACTIVE;

    @Column(name = "operating_hours", length = 120)
    private String operatingHours;

    @Column(name = "service_areas", length = 300)
    private String serviceAreas;

    @Column(name = "avg_fulfilment_hours", nullable = false, precision = 6, scale = 2)
    private BigDecimal avgFulfilmentHours = new BigDecimal("24.00");

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "gallery_urls", length = 1500)
    private String galleryUrls;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Warehouse() {
    }

    public Warehouse(String code, String name, String city, String state, String country,
                     BigDecimal distanceKm, BigDecimal fulfilmentCost, boolean active) {
        this.code = code;
        this.name = name;
        this.city = city;
        this.state = state;
        this.country = country;
        this.distanceKm = distanceKm;
        this.fulfilmentCost = fulfilmentCost;
        this.active = active;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(BigDecimal distanceKm) {
        this.distanceKm = distanceKm;
    }

    public BigDecimal getFulfilmentCost() {
        return fulfilmentCost;
    }

    public void setFulfilmentCost(BigDecimal fulfilmentCost) {
        this.fulfilmentCost = fulfilmentCost;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
        if (!active && this.status == WarehouseStatus.ACTIVE) {
            this.status = WarehouseStatus.INACTIVE;
        } else if (active && this.status == WarehouseStatus.INACTIVE) {
            this.status = WarehouseStatus.ACTIVE;
        }
    }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public int getCapacityUnits() { return capacityUnits; }
    public void setCapacityUnits(int capacityUnits) { this.capacityUnits = capacityUnits; }
    public WarehouseStatus getStatus() { return status; }
    public void setStatus(WarehouseStatus status) {
        this.status = status;
        this.active = (status == WarehouseStatus.ACTIVE);
    }
    public String getOperatingHours() { return operatingHours; }
    public void setOperatingHours(String operatingHours) { this.operatingHours = operatingHours; }
    public String getServiceAreas() { return serviceAreas; }
    public void setServiceAreas(String serviceAreas) { this.serviceAreas = serviceAreas; }
    public BigDecimal getAvgFulfilmentHours() { return avgFulfilmentHours; }
    public void setAvgFulfilmentHours(BigDecimal avgFulfilmentHours) { this.avgFulfilmentHours = avgFulfilmentHours; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getGalleryUrls() { return galleryUrls; }
    public void setGalleryUrls(String galleryUrls) { this.galleryUrls = galleryUrls; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
