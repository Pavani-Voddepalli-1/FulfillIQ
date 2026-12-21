package com.fulfilliq.config;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@ConfigurationProperties(prefix = "fulfilliq.allocation")
public class AllocationProperties {

    private BigDecimal distanceWeight = new BigDecimal("0.40");
    private BigDecimal costWeight = new BigDecimal("0.60");

    @PostConstruct
    void validate() {
        if (distanceWeight == null || distanceWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("fulfilliq.allocation.distance-weight must be non-negative");
        }
        if (costWeight == null || costWeight.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException("fulfilliq.allocation.cost-weight must be non-negative");
        }
        if (distanceWeight.add(costWeight).compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException("Sum of distance-weight and cost-weight must be greater than zero");
        }
    }

    public BigDecimal getDistanceWeight() {
        return distanceWeight;
    }

    public void setDistanceWeight(BigDecimal distanceWeight) {
        this.distanceWeight = distanceWeight;
    }

    public BigDecimal getCostWeight() {
        return costWeight;
    }

    public void setCostWeight(BigDecimal costWeight) {
        this.costWeight = costWeight;
    }
}
