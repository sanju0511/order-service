package com.ecommerce.orderservice.repository;

import com.ecommerce.orderservice.entities.Order;
import com.ecommerce.orderservice.entities.OrderStatus;
import com.ecommerce.orderservice.entities.SagaStatus;
import com.ecommerce.orderservice.entities.SagaStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderServiceRepository extends JpaRepository<Order,Long> {

    @Modifying
    @Query("""
    update Order o set o.orderStatus=:newStatus where o.id=:orderId and
    exists  (Select s.id from SagaExecution s
     where s.orderId=:orderId
    and s.recoveryLockToken=:token
    and  s.status In :statuses
    and s.recoveryLockedUntil>:now)
""")
    int updateOrderStatusWithRecoveryLock(@Param("orderId") Long orderId,
                                     @Param("statuses") List<SagaStatus> statuses,
                                     @Param("token") String token,
                                     @Param("now") LocalDateTime now,
                                     @Param("newStatus") OrderStatus newStatus);
}
