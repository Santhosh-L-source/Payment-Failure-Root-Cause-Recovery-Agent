package com.razorpay.recovery.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record MetricsResponse(
        Map<String, Double> recoveryRatePerBucket,
        Map<String, Double> avgTimeToRecoveryPerBucket,
        double falsePositiveEstimate,
        long exceptionCount,
        long totalEvents,
        long recoveredEvents,
        double overallRecoveryRate,
        BigDecimal revenueRecovered,
        BigDecimal revenuePending,
        BigDecimal revenueAtRisk,
        Map<Integer, Double> recoveryRateByHour,
        List<ActionPerformance> topRecoveryActions
) {
    public record ActionPerformance(String action, long count, double successRate) {}
}
