package com.razorpay.recovery.repository;

import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.enums.PaymentMethod;
import com.razorpay.recovery.enums.RecoveryState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentFailureEventRepository extends JpaRepository<PaymentFailureEvent, UUID> {

    List<PaymentFailureEvent> findByRecoveryState(RecoveryState state);

    List<PaymentFailureEvent> findByMerchantId(String merchantId);

    List<PaymentFailureEvent> findByPaymentMethod(PaymentMethod method);

    Optional<PaymentFailureEvent> findByMerchantIdAndTransactionRef(String merchantId, String transactionRef);

    long countByRecoveryState(RecoveryState state);

    @Query("SELECT SUM(e.amount) FROM PaymentFailureEvent e WHERE e.recoveryState = :state")
    BigDecimal sumAmountByRecoveryState(@Param("state") RecoveryState state);
}
