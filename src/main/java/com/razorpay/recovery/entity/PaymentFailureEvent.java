package com.razorpay.recovery.entity;

import com.razorpay.recovery.enums.NetworkSignal;
import com.razorpay.recovery.enums.PaymentMethod;
import com.razorpay.recovery.enums.RecoveryState;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_failure_events", uniqueConstraints = {
        @UniqueConstraint(name = "uk_merchant_txn_ref", columnNames = {"merchant_id", "transaction_ref"})
}, indexes = {
        @Index(name = "idx_recovery_state", columnList = "recovery_state"),
        @Index(name = "idx_merchant_id", columnList = "merchant_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentFailureEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "merchant_id", nullable = false)
    private String merchantId;

    @Column(name = "transaction_ref")
    private String transactionRef;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false)
    private PaymentMethod paymentMethod;

    @Column(name = "error_code", nullable = false)
    private String errorCode;

    @Column(name = "failure_timestamp", nullable = false)
    private LocalDateTime failureTimestamp;

    @Column(name = "time_of_day")
    private String timeOfDay;

    @Column(name = "retry_count")
    private int retryCount;

    @Column(name = "device_type")
    private String deviceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "network_signal")
    private NetworkSignal networkSignal;

    @Column(name = "otp_attempts")
    private Integer otpAttempts;

    @Column(name = "risk_score")
    private double riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "recovery_state")
    @Builder.Default
    private RecoveryState recoveryState = RecoveryState.FAILED;

    @Column(name = "nudge_count")
    @Builder.Default
    private int nudgeCount = 0;
}
