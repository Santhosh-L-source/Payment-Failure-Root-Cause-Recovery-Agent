package com.razorpay.recovery.controller;

import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.service.RecoveryStateMachine;
import com.razorpay.recovery.util.EventGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/simulate")
public class SimulationController {

    private static final Logger log = LoggerFactory.getLogger(SimulationController.class);

    private final PaymentFailureEventRepository eventRepository;
    private final RecoveryStateMachine stateMachine;

    public SimulationController(
            PaymentFailureEventRepository eventRepository,
            RecoveryStateMachine stateMachine) {
        this.eventRepository = eventRepository;
        this.stateMachine = stateMachine;
    }

    @PostMapping("/event")
    public ResponseEntity<Map<String, Object>> simulateEvent() {
        PaymentFailureEvent event = EventGenerator.generateRandom();
        event = eventRepository.save(event);

        RecoveryActionLog actionLog = stateMachine.processEvent(event);

        Map<String, Object> result = new HashMap<>();
        result.put("event", event);
        result.put("classification", actionLog);
        result.put("timestamp", System.currentTimeMillis());

        log.info("Simulated event {} → bucket={}, confidence={}, action={}",
                event.getEventId(), actionLog.getPredictedBucket(),
                actionLog.getConfidenceScore(), actionLog.getActionTaken());

        return ResponseEntity.ok(result);
    }

    @PostMapping("/burst")
    public ResponseEntity<Map<String, Object>> simulateBurst(@RequestParam(defaultValue = "5") int count) {
        count = Math.min(count, 20);

        List<Map<String, Object>> results = new ArrayList<>();
        int success = 0;
        int failed = 0;

        for (int i = 0; i < count; i++) {
            try {
                PaymentFailureEvent event = EventGenerator.generateRandom();
                event = eventRepository.save(event);
                RecoveryActionLog actionLog = stateMachine.processEvent(event);

                Map<String, Object> item = new HashMap<>();
                item.put("eventId", event.getEventId());
                item.put("errorCode", event.getErrorCode());
                item.put("amount", event.getAmount());
                item.put("bucket", actionLog.getPredictedBucket());
                item.put("confidence", actionLog.getConfidenceScore());
                item.put("action", actionLog.getActionTaken());
                results.add(item);
                success++;
            } catch (Exception e) {
                failed++;
                log.error("Simulation burst item {} failed: {}", i, e.getMessage());
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("generated", success);
        response.put("failed", failed);
        response.put("results", results);

        log.info("Burst simulation complete: {}/{} succeeded", success, count);
        return ResponseEntity.ok(response);
    }
}
