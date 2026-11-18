package com.ecommerce.orderservice.entities;

public enum SagaStatus {
    RUNNING,
    COMPLETED,
    COMPENSATING,
    CANCELLED,
    FAILED,
    MANUAL_INTERVENTION

}
