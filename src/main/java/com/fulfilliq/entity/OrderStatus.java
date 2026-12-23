package com.fulfilliq.entity;

public enum OrderStatus {
    ALLOCATED,
    RESERVED,
    PICKING,
    PACKED,
    DISPATCHED,
    IN_TRANSIT,
    DELIVERED,
    CANCELLED,
    RETURN_REQUESTED,
    RETURNED
}
