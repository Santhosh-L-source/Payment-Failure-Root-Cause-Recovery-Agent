package com.razorpay.recovery.controller;

import com.razorpay.recovery.seeder.DataSeeder;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Logger log = LoggerFactory.getLogger(AdminController.class);

    private final CircuitBreaker groqCircuitBreaker;
    private final DataSeeder dataSeeder;

    public AdminController(CircuitBreaker groqCircuitBreaker, DataSeeder dataSeeder) {
        this.groqCircuitBreaker = groqCircuitBreaker;
        this.dataSeeder = dataSeeder;
    }

    @GetMapping("/circuit-breaker/state")
    public ResponseEntity<Map<String, Object>> getCircuitBreakerState() {
        var metrics = groqCircuitBreaker.getMetrics();
        return ResponseEntity.ok(Map.of(
                "name", groqCircuitBreaker.getName(),
                "state", groqCircuitBreaker.getState().name(),
                "failureRate", metrics.getFailureRate(),
                "numberOfSuccessfulCalls", metrics.getNumberOfSuccessfulCalls(),
                "numberOfFailedCalls", metrics.getNumberOfFailedCalls(),
                "numberOfNotPermittedCalls", metrics.getNumberOfNotPermittedCalls()
        ));
    }

    @PostMapping("/circuit-breaker/force-open")
    public ResponseEntity<Map<String, String>> forceOpen() {
        groqCircuitBreaker.transitionToOpenState();
        log.warn("[admin] Circuit breaker manually forced OPEN");
        return ResponseEntity.ok(Map.of(
                "state", groqCircuitBreaker.getState().name(),
                "message", "Circuit breaker forced OPEN — classification will fast-fail to MANUAL_REVIEW"
        ));
    }

    @PostMapping("/circuit-breaker/reset")
    public ResponseEntity<Map<String, String>> reset() {
        groqCircuitBreaker.transitionToClosedState();
        groqCircuitBreaker.reset();
        log.info("[admin] Circuit breaker reset to CLOSED");
        return ResponseEntity.ok(Map.of(
                "state", groqCircuitBreaker.getState().name(),
                "message", "Circuit breaker reset to CLOSED — normal classification resumed"
        ));
    }

    @RequestMapping(value = "/reset-demo", method = {RequestMethod.POST, RequestMethod.GET})
    public ResponseEntity<Map<String, String>> resetDemo() {
        dataSeeder.resetAndSeed();
        groqCircuitBreaker.transitionToClosedState();
        groqCircuitBreaker.reset();
        log.info("[admin] Demo data reset and re-seeded");
        return ResponseEntity.ok(Map.of(
                "message", "Database wiped and re-seeded with 75 demo events"
        ));
    }
}
