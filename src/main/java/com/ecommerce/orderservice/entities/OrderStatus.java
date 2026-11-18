package com.ecommerce.orderservice.entities;

public enum OrderStatus {
    CREATED,
    CONFIRMED,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    CANCELLATION_REQUESTED
}
