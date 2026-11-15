package com.ecommerce.orderservice.dto;

import com.ecommerce.orderservice.entities.SagaStatus;
import com.ecommerce.orderservice.entities.SagaStep;

import java.time.LocalDateTime;

public class SagaResponse {

    private final Long orderId;
    private final SagaStep currentStep;
    private final SagaStatus status;
    private final String failureReason;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private Integer recoveryAttempts;
    private LocalDateTime lastRecoveryAttemptAt;
    private String lastRecoverError;

    public SagaResponse(Long orderId, SagaStep currentStep, SagaStatus status, String failureReason, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.orderId = orderId;
        this.currentStep = currentStep;
        this.status = status;
        this.failureReason = failureReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public SagaResponse(Long orderId, SagaStep currentStep, SagaStatus status, String failureReason, LocalDateTime createdAt, LocalDateTime updatedAt, Integer recoveryAttempts, LocalDateTime lastRecoveryAttemptAt, String lastRecoverError) {
        this.orderId = orderId;
        this.currentStep = currentStep;
        this.status = status;
        this.failureReason = failureReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.recoveryAttempts = recoveryAttempts;
        this.lastRecoveryAttemptAt = lastRecoveryAttemptAt;
        this.lastRecoverError = lastRecoverError;
    }

    public Long getOrderId() {
        return orderId;
    }

    public SagaStep getCurrentStep() {
        return currentStep;
    }

    public SagaStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Integer getRecoveryAttempts() {
        return recoveryAttempts;
    }

    public void setRecoveryAttempts(Integer recoveryAttempts) {
        this.recoveryAttempts = recoveryAttempts;
    }

    public LocalDateTime getLastRecoveryAttemptAt() {
        return lastRecoveryAttemptAt;
    }

    public void setLastRecoveryAttemptAt(LocalDateTime lastRecoveryAttemptAt) {
        this.lastRecoveryAttemptAt = lastRecoveryAttemptAt;
    }

    public String getLastRecoverError() {
        return lastRecoverError;
    }

    public void setLastRecoverError(String lastRecoverError) {
        this.lastRecoverError = lastRecoverError;
    }
}