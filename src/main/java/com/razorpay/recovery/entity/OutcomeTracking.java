package com.razorpay.recovery.entity;

import com.razorpay.recovery.enums.StoppedReason;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "outcome_tracking", indexes = {
        @Index(name = "idx_outcome_event_id", columnList = "event_id")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutcomeTracking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "retry_success")
    private boolean retrySuccess;

    @Column(name = "retry_timestamp")
    private LocalDateTime retryTimestamp;

    @Column(name = "attempts_before_success")
    private int attemptsBeforeSuccess;

    @Enumerated(EnumType.STRING)
    @Column(name = "stopped_reason")
    private StoppedReason stoppedReason;
}
