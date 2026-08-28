package com.razorpay.recovery.controller;

import com.razorpay.recovery.dto.MetricsResponse;
import com.razorpay.recovery.dto.RetryOutcomeRequest;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.enums.RecoveryState;
import com.razorpay.recovery.repository.OutcomeTrackingRepository;
import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.repository.RecoveryActionLogRepository;
import com.razorpay.recovery.service.MetricsService;
import com.razorpay.recovery.service.RecoveryStateMachine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class PaymentEventController {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventController.class);

    private final PaymentFailureEventRepository eventRepository;
    private final RecoveryActionLogRepository actionLogRepository;
    private final OutcomeTrackingRepository outcomeRepository;
    private final RecoveryStateMachine stateMachine;
    private final MetricsService metricsService;

    public PaymentEventController(
            PaymentFailureEventRepository eventRepository,
            RecoveryActionLogRepository actionLogRepository,
            OutcomeTrackingRepository outcomeRepository,
            RecoveryStateMachine stateMachine,
            MetricsService metricsService) {
        this.eventRepository = eventRepository;
        this.actionLogRepository = actionLogRepository;
        this.outcomeRepository = outcomeRepository;
        this.stateMachine = stateMachine;
        this.metricsService = metricsService;
    }

    @PostMapping("/events")
    public ResponseEntity<?> ingestEvent(@RequestBody PaymentFailureEvent event) {
        // Idempotent: check for existing event with same merchant+transactionRef
        if (event.getTransactionRef() != null && event.getMerchantId() != null) {
            var existing = eventRepository.findByMerchantIdAndTransactionRef(
                    event.getMerchantId(), event.getTransactionRef());
            if (existing.isPresent()) {
                log.info("[ingest] Duplicate event detected: merchant={}, txnRef={} — returning existing",
                        event.getMerchantId(), event.getTransactionRef());
                return ResponseEntity.ok(existing.get());
            }
        }

        try {
            event.setRecoveryState(RecoveryState.PENDING_CLASSIFICATION);
            PaymentFailureEvent saved = eventRepository.save(event);

            // Async classification — returns immediately
            stateMachine.processEventAsync(saved.getEventId());

            return ResponseEntity.accepted().body(saved);
        } catch (DataIntegrityViolationException e) {
            // Race condition: concurrent insert of same merchant+txnRef
            var existing = eventRepository.findByMerchantIdAndTransactionRef(
                    event.getMerchantId(), event.getTransactionRef());
            return existing.map(v -> ResponseEntity.ok((Object) v))
                    .orElse(ResponseEntity.status(409).body("Duplicate event"));
        }
    }

    @GetMapping("/events")
    public ResponseEntity<List<Map<String, Object>>> listEvents() {
        List<PaymentFailureEvent> events = eventRepository.findAll();
        List<Map<String, Object>> enriched = events.stream().map(event -> {
            Map<String, Object> item = new HashMap<>();
            item.put("eventId", event.getEventId());
            item.put("merchantId", event.getMerchantId());
            item.put("customerId", event.getCustomerId());
            item.put("amount", event.getAmount());
            item.put("paymentMethod", event.getPaymentMethod());
            item.put("errorCode", event.getErrorCode());
            item.put("failureTimestamp", event.getFailureTimestamp());
            item.put("timeOfDay", event.getTimeOfDay());
            item.put("retryCount", event.getRetryCount());
            item.put("deviceType", event.getDeviceType());
            item.put("networkSignal", event.getNetworkSignal());
            item.put("otpAttempts", event.getOtpAttempts());
            item.put("riskScore", event.getRiskScore());
            item.put("recoveryState", event.getRecoveryState());
            item.put("nudgeCount", event.getNudgeCount());

            List<RecoveryActionLog> actions = actionLogRepository.findByEventId(event.getEventId());
            if (!actions.isEmpty()) {
                RecoveryActionLog latest = actions.get(actions.size() - 1);
                item.put("predictedBucket", latest.getPredictedBucket());
                item.put("confidenceScore", latest.getConfidenceScore());
                item.put("reasoningText", latest.getReasoningText());
                item.put("actionTaken", latest.getActionTaken());
            }
            return item;
        }).toList();
        return ResponseEntity.ok(enriched);
    }

    @GetMapping("/events/{id}")
    public ResponseEntity<Map<String, Object>> getEvent(@PathVariable UUID id) {
        return eventRepository.findById(id)
                .map(event -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("event", event);
                    response.put("actions", actionLogRepository.findByEventId(id));
                    response.put("outcome", outcomeRepository.findByEventId(id).orElse(null));
                    return ResponseEntity.ok(response);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/events/{id}/retry-outcome")
    public ResponseEntity<String> recordRetryOutcome(
            @PathVariable UUID id,
            @RequestBody RetryOutcomeRequest request) {
        stateMachine.recordOutcome(id, request.success(), request.attemptsBeforeSuccess());
        return ResponseEntity.ok("Outcome recorded");
    }

    @GetMapping("/metrics")
    public ResponseEntity<MetricsResponse> getMetrics() {
        return ResponseEntity.ok(metricsService.calculateMetrics());
    }

    @PostMapping("/events/{id}/classify")
    public ResponseEntity<RecoveryActionLog> classifyEvent(@PathVariable UUID id) {
        return eventRepository.findById(id)
                .map(event -> ResponseEntity.ok(stateMachine.processEvent(event)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/events/classify-all")
    public ResponseEntity<Map<String, Object>> classifyAll() {
        List<PaymentFailureEvent> events = eventRepository.findByRecoveryState(RecoveryState.FAILED);
        int processed = 0;
        int failed = 0;

        for (PaymentFailureEvent event : events) {
            try {
                stateMachine.processEvent(event);
                processed++;
            } catch (Exception e) {
                log.error("[classify-all] Failed to process event {}: {}", event.getEventId(), e.getMessage());
                failed++;
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("processed", processed);
        result.put("failed", failed);
        result.put("total", events.size());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/events/exceptions")
    public ResponseEntity<List<Map<String, Object>>> getExceptions() {
        List<PaymentFailureEvent> events = eventRepository.findByRecoveryState(RecoveryState.MANUAL_REVIEW);
        List<Map<String, Object>> enriched = events.stream().map(event -> {
            Map<String, Object> item = new HashMap<>();
            item.put("eventId", event.getEventId());
            item.put("merchantId", event.getMerchantId());
            item.put("customerId", event.getCustomerId());
            item.put("amount", event.getAmount());
            item.put("paymentMethod", event.getPaymentMethod());
            item.put("errorCode", event.getErrorCode());
            item.put("failureTimestamp", event.getFailureTimestamp());
            item.put("riskScore", event.getRiskScore());
            item.put("networkSignal", event.getNetworkSignal());
            item.put("otpAttempts", event.getOtpAttempts());
            item.put("recoveryState", event.getRecoveryState());

            List<RecoveryActionLog> actions = actionLogRepository.findByEventId(event.getEventId());
            if (!actions.isEmpty()) {
                RecoveryActionLog latest = actions.get(actions.size() - 1);
                item.put("predictedBucket", latest.getPredictedBucket());
                item.put("confidenceScore", latest.getConfidenceScore());
                item.put("reasoningText", latest.getReasoningText());
                item.put("actionTaken", latest.getActionTaken());
            }
            return item;
        }).toList();
        return ResponseEntity.ok(enriched);
    }
}
