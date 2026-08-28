package com.razorpay.recovery.service;

import com.razorpay.recovery.dto.MetricsResponse;
import com.razorpay.recovery.entity.OutcomeTracking;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.enums.Channel;
import com.razorpay.recovery.enums.FailureBucket;
import com.razorpay.recovery.enums.RecoveryState;
import com.razorpay.recovery.repository.OutcomeTrackingRepository;
import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.repository.RecoveryActionLogRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MetricsService {

    private final PaymentFailureEventRepository eventRepository;
    private final RecoveryActionLogRepository actionLogRepository;
    private final OutcomeTrackingRepository outcomeRepository;

    public MetricsService(
            PaymentFailureEventRepository eventRepository,
            RecoveryActionLogRepository actionLogRepository,
            OutcomeTrackingRepository outcomeRepository) {
        this.eventRepository = eventRepository;
        this.actionLogRepository = actionLogRepository;
        this.outcomeRepository = outcomeRepository;
    }

    public MetricsResponse calculateMetrics() {
        long totalEvents = eventRepository.count();
        List<OutcomeTracking> allOutcomes = outcomeRepository.findAll();
        List<RecoveryActionLog> allActions = actionLogRepository.findAll();
        List<PaymentFailureEvent> allEvents = eventRepository.findAll();

        long recoveredEvents = allOutcomes.stream().filter(OutcomeTracking::isRetrySuccess).count();
        double overallRecoveryRate = totalEvents > 0 ? (double) recoveredEvents / totalEvents : 0.0;

        Map<String, Double> recoveryRatePerBucket = calculateRecoveryRatePerBucket(allActions, allOutcomes);
        Map<String, Double> avgTimeToRecovery = calculateAvgTimeToRecovery(allOutcomes);
        double falsePositiveEstimate = estimateFalsePositives(allActions, allOutcomes);
        long exceptionCount = eventRepository.countByRecoveryState(RecoveryState.MANUAL_REVIEW);

        BigDecimal revenueRecovered = calculateRevenueRecovered(allEvents, allOutcomes);
        BigDecimal revenuePending = safeSum(eventRepository.sumAmountByRecoveryState(RecoveryState.ACTION_TAKEN),
                eventRepository.sumAmountByRecoveryState(RecoveryState.RETRY_PENDING));
        BigDecimal revenueAtRisk = Optional.ofNullable(eventRepository.sumAmountByRecoveryState(RecoveryState.MANUAL_REVIEW))
                .orElse(BigDecimal.ZERO);

        Map<Integer, Double> recoveryRateByHour = calculateRecoveryRateByHour(allEvents, allOutcomes);
        List<MetricsResponse.ActionPerformance> topRecoveryActions = calculateTopActions(allActions, allOutcomes);

        return new MetricsResponse(
                recoveryRatePerBucket,
                avgTimeToRecovery,
                falsePositiveEstimate,
                exceptionCount,
                totalEvents,
                recoveredEvents,
                overallRecoveryRate,
                revenueRecovered,
                revenuePending,
                revenueAtRisk,
                recoveryRateByHour,
                topRecoveryActions
        );
    }

    private BigDecimal calculateRevenueRecovered(List<PaymentFailureEvent> events, List<OutcomeTracking> outcomes) {
        Set<UUID> successEventIds = outcomes.stream()
                .filter(OutcomeTracking::isRetrySuccess)
                .map(OutcomeTracking::getEventId)
                .collect(Collectors.toSet());

        return events.stream()
                .filter(e -> successEventIds.contains(e.getEventId()))
                .map(PaymentFailureEvent::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal safeSum(BigDecimal a, BigDecimal b) {
        BigDecimal first = a != null ? a : BigDecimal.ZERO;
        BigDecimal second = b != null ? b : BigDecimal.ZERO;
        return first.add(second);
    }

    private Map<Integer, Double> calculateRecoveryRateByHour(List<PaymentFailureEvent> events, List<OutcomeTracking> outcomes) {
        Set<UUID> successEventIds = outcomes.stream()
                .filter(OutcomeTracking::isRetrySuccess)
                .map(OutcomeTracking::getEventId)
                .collect(Collectors.toSet());

        Map<Integer, Long> totalByHour = new HashMap<>();
        Map<Integer, Long> recoveredByHour = new HashMap<>();

        for (PaymentFailureEvent event : events) {
            int hour = event.getFailureTimestamp().getHour();
            totalByHour.merge(hour, 1L, Long::sum);
            if (successEventIds.contains(event.getEventId())) {
                recoveredByHour.merge(hour, 1L, Long::sum);
            }
        }

        Map<Integer, Double> rateByHour = new TreeMap<>();
        for (int h = 0; h < 24; h++) {
            long total = totalByHour.getOrDefault(h, 0L);
            long recovered = recoveredByHour.getOrDefault(h, 0L);
            rateByHour.put(h, total > 0 ? Math.round((double) recovered / total * 100.0) / 100.0 : 0.0);
        }
        return rateByHour;
    }

    private List<MetricsResponse.ActionPerformance> calculateTopActions(List<RecoveryActionLog> actions, List<OutcomeTracking> outcomes) {
        Map<UUID, Boolean> outcomeMap = outcomes.stream()
                .collect(Collectors.toMap(OutcomeTracking::getEventId, OutcomeTracking::isRetrySuccess, (a, b) -> a));

        Map<String, Long> actionCounts = new HashMap<>();
        Map<String, Long> actionSuccesses = new HashMap<>();

        for (RecoveryActionLog action : actions) {
            String actionName = action.getActionTaken();
            actionCounts.merge(actionName, 1L, Long::sum);
            if (Boolean.TRUE.equals(outcomeMap.get(action.getEventId()))) {
                actionSuccesses.merge(actionName, 1L, Long::sum);
            }
        }

        return actionCounts.entrySet().stream()
                .map(entry -> {
                    String action = entry.getKey();
                    long count = entry.getValue();
                    long successes = actionSuccesses.getOrDefault(action, 0L);
                    double rate = count > 0 ? Math.round((double) successes / count * 100.0) / 100.0 : 0.0;
                    return new MetricsResponse.ActionPerformance(action, count, rate);
                })
                .sorted(Comparator.comparingDouble(MetricsResponse.ActionPerformance::successRate).reversed())
                .toList();
    }

    private Map<String, Double> calculateRecoveryRatePerBucket(
            List<RecoveryActionLog> actions, List<OutcomeTracking> outcomes) {

        Map<UUID, Boolean> outcomeMap = outcomes.stream()
                .collect(Collectors.toMap(OutcomeTracking::getEventId, OutcomeTracking::isRetrySuccess, (a, b) -> a));

        Map<String, Long> totalPerBucket = new HashMap<>();
        Map<String, Long> recoveredPerBucket = new HashMap<>();

        for (RecoveryActionLog action : actions) {
            String bucket = action.getPredictedBucket().name();
            totalPerBucket.merge(bucket, 1L, Long::sum);

            if (Boolean.TRUE.equals(outcomeMap.get(action.getEventId()))) {
                recoveredPerBucket.merge(bucket, 1L, Long::sum);
            }
        }

        Map<String, Double> rates = new HashMap<>();
        for (FailureBucket bucket : FailureBucket.values()) {
            String name = bucket.name();
            long total = totalPerBucket.getOrDefault(name, 0L);
            long recovered = recoveredPerBucket.getOrDefault(name, 0L);
            rates.put(name, total > 0 ? (double) recovered / total : 0.0);
        }
        return rates;
    }

    private Map<String, Double> calculateAvgTimeToRecovery(List<OutcomeTracking> outcomes) {
        Map<UUID, OutcomeTracking> outcomeByEvent = outcomes.stream()
                .filter(OutcomeTracking::isRetrySuccess)
                .collect(Collectors.toMap(OutcomeTracking::getEventId, o -> o, (a, b) -> a));

        List<RecoveryActionLog> allActions = actionLogRepository.findAll();
        Map<UUID, FailureBucket> bucketByEvent = allActions.stream()
                .collect(Collectors.toMap(RecoveryActionLog::getEventId, RecoveryActionLog::getPredictedBucket, (a, b) -> a));

        Map<String, List<Integer>> attemptsByBucket = new HashMap<>();
        for (Map.Entry<UUID, OutcomeTracking> entry : outcomeByEvent.entrySet()) {
            FailureBucket bucket = bucketByEvent.get(entry.getKey());
            if (bucket != null) {
                attemptsByBucket.computeIfAbsent(bucket.name(), k -> new ArrayList<>())
                        .add(entry.getValue().getAttemptsBeforeSuccess());
            }
        }

        Map<String, Double> avgTimes = new HashMap<>();
        for (FailureBucket bucket : FailureBucket.values()) {
            List<Integer> attempts = attemptsByBucket.getOrDefault(bucket.name(), Collections.emptyList());
            if (attempts.isEmpty()) {
                avgTimes.put(bucket.name(), 0.0);
            } else {
                double avg = attempts.stream().mapToInt(Integer::intValue).average().orElse(0.0);
                avgTimes.put(bucket.name(), Math.round(avg * 10.0) / 10.0);
            }
        }
        return avgTimes;
    }

    private double estimateFalsePositives(List<RecoveryActionLog> actions, List<OutcomeTracking> outcomes) {
        Map<UUID, Boolean> outcomeMap = outcomes.stream()
                .collect(Collectors.toMap(OutcomeTracking::getEventId, OutcomeTracking::isRetrySuccess, (a, b) -> a));

        long nudgesSent = actions.stream()
                .filter(a -> a.getChannel() != null && a.getChannel() != Channel.NONE)
                .count();

        long nudgesWithoutOutcome = actions.stream()
                .filter(a -> a.getChannel() != null && a.getChannel() != Channel.NONE)
                .filter(a -> !outcomeMap.containsKey(a.getEventId()))
                .count();

        return nudgesSent > 0 ? (double) nudgesWithoutOutcome / nudgesSent : 0.0;
    }
}
