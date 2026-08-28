package com.razorpay.recovery.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class ResilienceConfig {

    private static final Logger log = LoggerFactory.getLogger(ResilienceConfig.class);

    private final RecoveryProperties properties;

    public ResilienceConfig(RecoveryProperties properties) {
        this.properties = properties;
    }

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        var cbProps = properties.getCircuitBreaker();
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(cbProps.getFailureRateThreshold())
                .slidingWindowSize(cbProps.getSlidingWindowSize())
                .minimumNumberOfCalls(cbProps.getMinimumNumberOfCalls())
                .waitDurationInOpenState(Duration.ofMillis(cbProps.getWaitDurationInOpenStateMs()))
                .permittedNumberOfCallsInHalfOpenState(cbProps.getPermittedNumberOfCallsInHalfOpenState())
                .build();

        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(config);
        return registry;
    }

    @Bean
    public CircuitBreaker groqCircuitBreaker(CircuitBreakerRegistry registry) {
        CircuitBreaker cb = registry.circuitBreaker("groqClassification");
        cb.getEventPublisher()
                .onStateTransition(event ->
                        log.warn("CircuitBreaker [groqClassification] state transition: {}", event.getStateTransition()));
        return cb;
    }

    @Bean
    public RateLimiterRegistry rateLimiterRegistry() {
        var rlProps = properties.getRateLimiter();
        RateLimiterConfig config = RateLimiterConfig.custom()
                .limitForPeriod(rlProps.getLimitForPeriod())
                .limitRefreshPeriod(Duration.ofMillis(rlProps.getLimitRefreshPeriodMs()))
                .timeoutDuration(Duration.ofMillis(rlProps.getTimeoutDurationMs()))
                .build();

        return RateLimiterRegistry.of(config);
    }

    @Bean
    public RateLimiter whatsappRateLimiter(RateLimiterRegistry registry) {
        return registry.rateLimiter("whatsappSend");
    }
}
