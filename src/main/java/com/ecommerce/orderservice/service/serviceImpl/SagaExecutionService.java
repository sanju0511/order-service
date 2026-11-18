package com.ecommerce.orderservice.service.serviceImpl;

import com.ecommerce.orderservice.dto.SagaResponse;
import com.ecommerce.orderservice.entities.SagaExecution;
import com.ecommerce.orderservice.entities.SagaStatus;
import com.ecommerce.orderservice.entities.SagaStep;
import com.ecommerce.orderservice.exception.OrderNotFoundException;
import com.ecommerce.orderservice.repository.SagaExecutorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class SagaExecutionService {
    private static final long BASE_RETRY_DEALY_MINUTES=1;
    private static final long MAX_RETRY_DEALY_MINUTES=8;
    private static final Logger log = LoggerFactory.getLogger(SagaExecutionService.class);
    private final SagaExecutorRepository repository;

    public SagaExecutionService(SagaExecutorRepository repository) {
        this.repository = repository;
    }


    private Duration calculateRetryDelay(int recoveryAttempts){
        long delayMinutes=BASE_RETRY_DEALY_MINUTES;
        for (int i = 0; i < recoveryAttempts; i++) {
            delayMinutes=Math.min(delayMinutes*2,MAX_RETRY_DEALY_MINUTES);
        }
        return Duration.ofMinutes(delayMinutes);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SagaExecution startSaga(Long orderId){
        SagaExecution sagaExecution=new SagaExecution();
        sagaExecution.setOrderId(orderId);
        sagaExecution.setCurrentStep(SagaStep.ORDER_CREATED);
        sagaExecution.setStatus(SagaStatus.RUNNING);
        return repository.save(sagaExecution);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateSaga(Long orderId,SagaStep step){
        SagaExecution sagaExecution=getOrderDetails(orderId);
        sagaExecution.setCurrentStep(step);
         repository.save(sagaExecution);
    }


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeSaga(Long orderId){
        SagaExecution sagaExecution=getOrderDetails(orderId);
        sagaExecution.setCurrentStep(SagaStep.COMPLETED);
        sagaExecution.setStatus(SagaStatus.COMPLETED);
        repository.save(sagaExecution);

    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markCompensating(Long orderId,String reason){
        SagaExecution sagaExecution=getOrderDetails(orderId);

        sagaExecution.setStatus(SagaStatus.COMPENSATING);
        sagaExecution.setFailureReason(reason);
        repository.save(sagaExecution);

    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long orderId,String reason){
        SagaExecution sagaExecution=getOrderDetails(orderId);

        sagaExecution.setStatus(SagaStatus.FAILED);
        sagaExecution.setFailureReason(reason);
        repository.save(sagaExecution);

    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markCancelled(Long orderId, String reason) {

        SagaExecution saga = getOrderDetails(orderId);

        saga.setStatus(SagaStatus.CANCELLED);
        saga.setFailureReason(reason);

        repository.save(saga);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateStep(Long orderId, SagaStep step,String token) {

        int updatedRows= repository.updateStepWithRecoveryLock(orderId, List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                token, LocalDateTime.now(),step);

        if(updatedRows!=1){
            throw new IllegalStateException("Cannot update saga.Recovery claim is invalid or expired for order :"+orderId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeSagaWithRecoveryLock(Long orderId,String token) {

        int updatedRows= repository.completeSagaWithRecoveryLock(orderId, List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                token, LocalDateTime.now(),SagaStep.COMPLETED,SagaStatus.COMPLETED);

        if(updatedRows!=1){
            throw new IllegalStateException("Cannot complete saga.Recovery claim is invalid or expired for order :"+orderId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cancelSagaWithRecoveryLock(Long orderId,String token) {

        int updatedRows= repository.cancelSagaWithRecoveryLock(orderId, List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                token, LocalDateTime.now(),SagaStatus.CANCELLED);

        if(updatedRows!=1){
            throw new IllegalStateException("Cannot cancel saga.Recovery claim is invalid or expired for order :"+orderId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailedWithRecoveryLock(Long orderId,String token,String reason) {

        int updatedRows= repository.markFailedWithRecoveryLock(orderId, List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                token,LocalDateTime.now(),SagaStatus.FAILED,reason);

        if(updatedRows!=1){
            throw new IllegalStateException("Cannot mark failed.Recovery claim is invalid or expired for order :"+orderId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void incrementRecoveryAttempts(Long orderId,String token) {

        int updatedRows= repository.incrementRecoveryAttempts(orderId, List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                token,LocalDateTime.now());

        if(updatedRows!=1){
            throw new IllegalStateException("Cannot increment recovery attempts.Recovery claim is invalid or expired for order :"+orderId);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int moveExhaustedSagasToManualIntervention() {

        int updatedRows= repository.moveExhaustedSagasToManualIntervention(SagaStatus.FAILED,
                List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                5,
                             "Maximum recovery attempts exceeded.Manual intervention is needed",
                LocalDateTime.now());

        log.warn("Marked {} exhausted sagas as FAILED:",updatedRows);

       return updatedRows;
    }


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRecoveryError(Long orderId,String token,String error) {

        String safeError=error==null?"Unknown recovery Error":error.substring(0,Math.min(error.length(),1000));

        SagaExecution sagaExecution=repository.findByOrderId(orderId).orElseThrow(()->
                new OrderNotFoundException("Order not found :"+orderId));

        int attempts=sagaExecution.getRecoveryAttempts();

        Duration delay=calculateRetryDelay(attempts);

        LocalDateTime nextRecoveryAt=LocalDateTime.now().plus(delay);

        int updatedRows= repository.recordRecoveryError(orderId,
                List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                token,
                safeError,
                LocalDateTime.now(),
                nextRecoveryAt);

        if(updatedRows!=1){
            throw new IllegalStateException("Cannot record recovery error.claim is invalid or expired for order :"+orderId);
        }
    }

    @Transactional(readOnly = true)
    public SagaResponse getSagaByOrderId(Long orderId) {

        SagaExecution saga = getOrderDetails(orderId);

        return new SagaResponse(
                saga.getOrderId(),
                saga.getCurrentStep(),
                saga.getStatus(),
                saga.getFailureReason(),
                saga.getCreatedAt(),
                saga.getUpdatedAt(),
                saga.getRecoveryAttempts(),
                saga.getLastRecoveryAttemptAt(),
                saga.getLastRecoveryError()
        );
    }

    @Transactional(readOnly = true)
    public Page<SagaResponse> getSagasRequiringManualIntervention(Pageable pageable) {

        return repository
                .findByStatusOrderByUpdatedAtAsc(
                        SagaStatus.MANUAL_INTERVENTION,pageable
                )
                .stream()
                .map(saga -> new SagaResponse(
                        saga.getOrderId(),
                        saga.getCurrentStep(),
                        saga.getStatus(),
                        saga.getFailureReason(),
                        saga.getCreatedAt(),
                        saga.getUpdatedAt(),
                        saga.getRecoveryAttempts(),
                        saga.getLastRecoveryAttemptAt(),
                        saga.getLastRecoveryError()
                ))
                .toList();
    }



    public SagaExecution getOrderDetails(Long orderId){
        return repository.findByOrderId(orderId).orElseThrow(()->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found :"+orderId)
        );
    }
}
