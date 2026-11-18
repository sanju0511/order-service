package com.ecommerce.orderservice.service.serviceImpl;

import com.ecommerce.orderservice.entities.SagaExecution;
import com.ecommerce.orderservice.entities.SagaStatus;
import com.ecommerce.orderservice.repository.SagaExecutorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;


@Component
@ConditionalOnProperty(name = "shopshere.saga-recovery.enabled",
havingValue = "true",matchIfMissing = false)
public class SagaRecoveryScheduler {
    private static final Logger log =
            LoggerFactory.getLogger(SagaRecoveryScheduler.class);
    private static final int BATCH_SIZE=10;
    private static final int MAX_RECOVERY_ATTEMPTS=5;

    private final SagaExecutorRepository repository;
    private final SagaExecutorRecovery recovery;
    private final SagaExecutionService executionService;

    public SagaRecoveryScheduler(SagaExecutorRepository repository, SagaExecutorRecovery recovery, SagaExecutionService executionService) {
        this.repository = repository;
        this.recovery = recovery;
        this.executionService = executionService;
    }

    @Scheduled(fixedRate = 60000)
    public void findUnfinishedStages(){

        int updatedRows=executionService.moveExhaustedSagasToManualIntervention();
        log.info("Exhausted saga processing completed. Updated records :{}",updatedRows);

        LocalDateTime cutoffTime = LocalDateTime.now().minusMinutes(2);
        Slice<SagaExecution> unfinishedStages=repository.findEligibleSagasForRecovery(
                List.of(SagaStatus.RUNNING,SagaStatus.COMPENSATING),
                cutoffTime,
                LocalDateTime.now(),
                MAX_RECOVERY_ATTEMPTS,
                PageRequest.of(0,BATCH_SIZE, Sort.by("id").ascending())
        );

        log.info("Found {} stale sagas. More available : {}",unfinishedStages.getNumberOfElements(),unfinishedStages.hasNext());


        for (SagaExecution saga:unfinishedStages.getContent()) {
            Long orderId= saga.getOrderId();
            try{
                log.info("Starting recovery for order: {}",orderId);
                recovery.recoverOrder(orderId);
            }catch (Exception ex){

                log.error(
                        "Recovery failed for Order: {} | Reason : {}",
                        saga.getOrderId(),
                       ex.getMessage()
                );
            }


        }
    }
}
