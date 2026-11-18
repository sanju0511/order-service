package com.ecommerce.orderservice.repository;

import com.ecommerce.orderservice.entities.SagaExecution;
import com.ecommerce.orderservice.entities.SagaStatus;
import com.ecommerce.orderservice.entities.SagaStep;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SagaExecutorRepository extends JpaRepository<SagaExecution,Long> {

    Optional<SagaExecution> findByOrderId(Long orderId);

    Slice<SagaExecution> findByStatusInAndUpdatedAtBefore(
            List<SagaStatus> statuses,
            LocalDateTime cutoffTime,
            Pageable pageable
    );

    Page<SagaExecution> findByStatusOrderByUpdatedAtAsc(SagaStatus status,
                                                        Pageable pageable);


    @Query("""
     Select s from SagaExecution s where
       s.statuses in :statuses and
       s.updatedAt < :cutoffTime
       and (s.nextRecoveryAt is null or s.nextRecoveryAt<=:now)
       and s.recoveryAttempts<:maxAttempts
       order by s.id ASC
""")
    Slice<SagaExecution> findEligibleSagasForRecovery(
           @Param("statuses") List<SagaStatus> statuses,
           @Param("cutoffTime")  LocalDateTime cutoffTime,
           @Param("now") LocalDateTime now,
           @Param("maxAttempts") int maxAttempts,
            Pageable pageable
    );



    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
      select se from SagaExecution se where se.orderId=:orderId
""")
    Optional<SagaExecution> findByOrderIdForUpdate(@Param("orderId") Long orderId);



    @Modifying
    @Query("""
   Update SagaExecution s Set s.recoveryLockToken=:token,
   s.recoveryLockedUntil=:lockedUntil where s.orderId=:orderId
    and  s.status In :statuses 
    and coalesce(s.recoveryAttempts,0)<:maxAttempts
    and (s.recoveryLockedUntil is null or s.recoveryLockedUntil<:now)
""")
    int claimForRecovery(@Param("orderId") Long orderId,
                         @Param("statuses") List<SagaStatus> statuses,
                         @Param("token") String token,
                         @Param("now") LocalDateTime now,
                         @Param("lockedUntil") LocalDateTime locedUntil,
                         @Param("maxAttempts") Integer maxAttempts);

    @Query("""
     Select count(s)>0 from SagaExecution s where s.orderId=:orderId and
       s.recoveryLockToken=:token and
       s.recoveryLockedUntil > :now
""")
    boolean isRecoverClaimValid(@Param("orderId") Long orderId,
                                @Param("token") String token,
                                @Param("now") LocalDateTime now);


    @Modifying
    @Query("""
 update SagaExecution s set s.recoveryLockToken=null,
                            s.recoveryLockedUntil=null where 
                            
                       s.orderId=:orderId and s.recoveryLockToken=:token
""")
    int releaseRecoveryClaim(@Param("orderId") Long orderId,
                             @Param("token") String token);




    @Modifying
    @Query("""
   Update SagaExecution s Set s.recoveryLockToken=:token,
   s.recoveryLockedUntil=:newExpiry where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses 
    and s.recoveryLockedUntil>:now
""")
    int renewRecoveryClaim(@Param("orderId") Long orderId,
                         @Param("statuses") List<SagaStatus> statuses,
                         @Param("token") String token,
                         @Param("now") LocalDateTime now,
                         @Param("newExpiry") LocalDateTime newExpiry);


    @Modifying
    @Query("""
   Update SagaExecution s Set s.currentStep=:step,
   s.updatedAt=:now where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now
""")
    int updateStepWithRecoveryLock(@Param("orderId") Long orderId,
                           @Param("statuses") List<SagaStatus> statuses,
                           @Param("token") String token,
                           @Param("now") LocalDateTime now,
                           @Param("step") SagaStep step);



    @Modifying
    @Query("""
   Update SagaExecution s Set s.currentStep=:step,
     s.status=:status,
     s.recoveryLockToken=null,
     s.recoveryLockedUntil=null,
     s.nextRecoveryAt=null,
   s.updatedAt=:now where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now
""")
    int completeSagaWithRecoveryLock(@Param("orderId") Long orderId,
                                   @Param("statuses") List<SagaStatus> statuses,
                                   @Param("token") String token,
                                   @Param("now") LocalDateTime now,
                                   @Param("step") SagaStep step,
                                     @Param("status") SagaStatus status);


    @Modifying
    @Query("""
   Update SagaExecution s Set
     s.status=:status,
     s.recoveryLockToken=null,
     s.recoveryLockedUntil=null,
     s.nextRecoveryAt=null,
   s.updatedAt=:now
   where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now
""")
    int cancelSagaWithRecoveryLock(@Param("orderId") Long orderId,
                                     @Param("statuses") List<SagaStatus> statuses,
                                     @Param("token") String token,
                                     @Param("now") LocalDateTime now,
                                     @Param("status") SagaStatus status);

    @Modifying
    @Query("""
   Update SagaExecution s Set
    s.failureReason=:reason,
     s.status=:status,
     s.recoveryLockToken=null,
     s.recoveryLockedUntil=null,
     s.nextRecoveryAt=null,
   s.updatedAt=:now
   where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now
""")
    int markFailedWithRecoveryLock(@Param("orderId") Long orderId,
                                   @Param("statuses") List<SagaStatus> statuses,
                                   @Param("token") String token,
                                   @Param("now") LocalDateTime now,
                                   @Param("status") SagaStatus status,
                                   @Param("reason") String reason);

    @Modifying
    @Query("""
   Update SagaExecution s Set
    s.recoveryAttempts=COALESCE(s.recoveryAttempts,0)+1,
     s.lastRecoveryAttemptAt=:now,
     s.lastRecoveryError=null,
   s.updatedAt=:now
   where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now
""")
    int incrementRecoveryAttempts(@Param("orderId") Long orderId,
                                   @Param("statuses") List<SagaStatus> statuses,
                                   @Param("token") String token,
                                   @Param("now") LocalDateTime now);


    @Modifying(clearAutomatically = true,flushAutomatically = true)
    @Query("""
   Update SagaExecution s Set  s.lastRecoveryError=:error,
      s.updatedAt=:now,
      s.nextRecoveryAt=:nextRecoveryAt
   where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now
""")
    int recordRecoveryError(@Param("orderId") Long orderId,
                                  @Param("statuses") List<SagaStatus> statuses,
                                  @Param("token") String token,@Param("error") String error,
                                  @Param("now") LocalDateTime now,
                            @Param("nextRecoveryAt") LocalDateTime nextRecoveryAt);



    @Modifying(clearAutomatically = true,flushAutomatically = true)
    @Query("""
   Update SagaExecution s Set
      s.status=:targetStatus,
      s.updatedAt=:now,
      s.failureReason=:reason,
      s.recoveryLockedUntil=null,
      s.nextRecoveryAt=null,
      s.recoveryLockToken=null
   where s.status In :statuses
    and s.recoveryAttempts>=:maxAttempts
    and  (s.recoveryLockedUntil is NULL or s.recoveryLockedUntil<=:now)
""")
    int moveExhaustedSagasToManualIntervention(@Param("targetStatus") SagaStatus targetStatus,
                            @Param("statuses") List<SagaStatus> statuses,
                            @Param("maxAttempts") int maxAttempts,
                            @Param("reason") String reason,
                            @Param("now") LocalDateTime now);

}

