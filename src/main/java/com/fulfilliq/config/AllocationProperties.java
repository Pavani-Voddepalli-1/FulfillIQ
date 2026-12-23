package com.fulfilliq.config;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@ConfigurationProperties(prefix = "fulfilliq.allocation")
public class AllocationProperties {

    private BigDecimal distanceWeight = new BigDecimal("0.35");
    private BigDecimal costWeight = new BigDecimal("0.40");
    private BigDecimal capacityWeight = new BigDecimal("0.15");
    private BigDecimal timeWeight = new BigDecimal("0.10");
    private boolean allowSplitFulfilment = true;

    @PostConstruct
    void validate() {
        if (distanceWeight == null || distanceWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("fulfilliq.allocation.distance-weight must be non-negative");
        }
        if (costWeight == null || costWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("fulfilliq.allocation.cost-weight must be non-negative");
        }
        if (capacityWeight == null || capacityWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("fulfilliq.allocation.capacity-weight must be non-negative");
        }
        if (timeWeight == null || timeWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("fulfilliq.allocation.time-weight must be non-negative");
        }
        if (totalWeight().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Sum of allocation weights must be greater than zero");
        }
    }

    public BigDecimal totalWeight() {
        return distanceWeight.add(costWeight).add(capacityWeight).add(timeWeight);
    }

    public BigDecimal getDistanceWeight() { return distanceWeight; }
    public void setDistanceWeight(BigDecimal distanceWeight) { this.distanceWeight = distanceWeight; }
    public BigDecimal getCostWeight() { return costWeight; }
    public void setCostWeight(BigDecimal costWeight) { this.costWeight = costWeight; }
    public BigDecimal getCapacityWeight() { return capacityWeight; }
    public void setCapacityWeight(BigDecimal capacityWeight) { this.capacityWeight = capacityWeight; }
    public BigDecimal getTimeWeight() { return timeWeight; }
    public void setTimeWeight(BigDecimal timeWeight) { this.timeWeight = timeWeight; }
    public boolean isAllowSplitFulfilment() { return allowSplitFulfilment; }
    public void setAllowSplitFulfilment(boolean allowSplitFulfilment) { this.allowSplitFulfilment = allowSplitFulfilment; }
}
