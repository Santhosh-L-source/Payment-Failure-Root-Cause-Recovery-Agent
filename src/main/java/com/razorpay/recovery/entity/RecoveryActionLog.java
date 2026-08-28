package com.razorpay.recovery.entity;

import com.razorpay.recovery.enums.Channel;
import com.razorpay.recovery.enums.FailureBucket;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "recovery_action_log", indexes = {
        @Index(name = "idx_action_event_id", columnList = "event_id"),
        @Index(name = "idx_action_bucket", columnList = "predicted_bucket"),
        @Index(name = "idx_action_confidence", columnList = "confidence_score")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecoveryActionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "action_id")
    private UUID actionId;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Enumerated(EnumType.STRING)
    @Column(name = "predicted_bucket", nullable = false)
    private FailureBucket predictedBucket;

    @Column(name = "confidence_score")
    private double confidenceScore;

    @Column(name = "action_taken")
    private String actionTaken;

    @Column(name = "action_timestamp")
    private LocalDateTime actionTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel")
    private Channel channel;

    @Column(name = "reasoning_text", length = 1000)
    private String reasoningText;
}
