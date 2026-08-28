package com.razorpay.recovery.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "recovery")
public class RecoveryProperties {

    private double confidenceThreshold = 0.6;
    private int maxNudges = 3;

    private Retry retry = new Retry();
    private CircuitBreaker circuitBreaker = new CircuitBreaker();
    private RateLimiter rateLimiter = new RateLimiter();
    private Async async = new Async();

    @Data
    public static class Retry {
        private int maxAttempts = 3;
        private long initialBackoffMs = 1000;
        private double multiplier = 2.0;
    }

    @Data
    public static class CircuitBreaker {
        private int failureRateThreshold = 50;
        private int slidingWindowSize = 20;
        private int minimumNumberOfCalls = 10;
        private long waitDurationInOpenStateMs = 30000;
        private int permittedNumberOfCallsInHalfOpenState = 5;
    }

    @Data
    public static class RateLimiter {
        private int limitForPeriod = 5;
        private long limitRefreshPeriodMs = 1000;
        private long timeoutDurationMs = 5000;
    }

    @Data
    public static class Async {
        private int corePoolSize = 4;
        private int maxPoolSize = 8;
        private int queueCapacity = 100;
        private String threadNamePrefix = "classify-";
    }
}
