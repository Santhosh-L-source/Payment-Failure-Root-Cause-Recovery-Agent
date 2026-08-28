package com.razorpay.recovery.seeder;

import com.razorpay.recovery.entity.OutcomeTracking;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.enums.*;
import com.razorpay.recovery.repository.OutcomeTrackingRepository;
import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.repository.RecoveryActionLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final PaymentFailureEventRepository repository;
    private final RecoveryActionLogRepository actionLogRepository;
    private final OutcomeTrackingRepository outcomeRepository;
    private final Random random = new Random(42);

    private static final String[] ERROR_CODES = {
            "BAD_REQUEST_ERROR", "GATEWAY_ERROR", "SERVER_ERROR", "PAYMENT_DECLINED",
            "INSUFFICIENT_FUNDS_ERROR", "OTP_INCORRECT", "SESSION_EXPIRED",
            "NETWORK_TIMEOUT", "HIGH_RISK_SCORE", "CVV_MISMATCH", "ISSUER_UNAVAILABLE"
    };

    private static final String[] DEVICE_TYPES = {"mobile", "desktop", "tablet"};
    private static final String[] TIMES_OF_DAY = {"morning", "afternoon", "evening", "night", "late_night"};
    private static final String[] MERCHANT_IDS = {"merch_001", "merch_002", "merch_003", "merch_004", "merch_005"};

    public DataSeeder(PaymentFailureEventRepository repository,
                      RecoveryActionLogRepository actionLogRepository,
                      OutcomeTrackingRepository outcomeRepository) {
        this.repository = repository;
        this.actionLogRepository = actionLogRepository;
        this.outcomeRepository = outcomeRepository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            log.info("Database already seeded with {} events. Skipping.", repository.count());
            return;
        }
        seed();
    }

    @Transactional
    public void resetAndSeed() {
        log.info("Resetting database and re-seeding...");
        outcomeRepository.deleteAll();
        actionLogRepository.deleteAll();
        repository.deleteAll();
        random.setSeed(42);
        seed();
    }

    private void seed() {
        log.info("Seeding database with 75 synthetic payment failure events...");
        List<PaymentFailureEvent> events = new ArrayList<>();

        // Batch 1: Clear BANK_DECLINE cases (15 events)
        for (int i = 0; i < 15; i++) {
            events.add(createBankDeclineEvent(i));
        }

        // Batch 2: Clear USER_ERROR cases (15 events)
        for (int i = 0; i < 15; i++) {
            events.add(createUserErrorEvent(i));
        }

        // Batch 3: Clear TECHNICAL_FAILURE cases (12 events)
        for (int i = 0; i < 12; i++) {
            events.add(createTechnicalFailureEvent(i));
        }

        // Batch 4: Clear INSUFFICIENT_FUNDS cases (8 events)
        for (int i = 0; i < 8; i++) {
            events.add(createInsufficientFundsEvent(i));
        }

        // Batch 5: Clear FRAUD_RISK cases (5 events)
        for (int i = 0; i < 5; i++) {
            events.add(createFraudRiskEvent(i));
        }

        // Batch 6: AMBIGUOUS cases (20 events) - intentionally messy
        for (int i = 0; i < 20; i++) {
            events.add(createAmbiguousEvent(i));
        }

        List<PaymentFailureEvent> saved = repository.saveAll(events);
        log.info("Seeded {} payment failure events.", saved.size());

        seedClassificationsAndOutcomes(saved);
        log.info("Seeded action logs and outcomes for realistic dashboard metrics.");
    }

    private void seedClassificationsAndOutcomes(List<PaymentFailureEvent> events) {
        int recoveredCount = 0;
        for (int i = 0; i < events.size(); i++) {
            PaymentFailureEvent event = events.get(i);
            FailureBucket bucket = inferBucket(event);
            double confidence = inferConfidence(event, bucket);
            RecommendedAction action = mapBucketToAction(bucket);

            if (confidence < 0.6) {
                event.setRecoveryState(RecoveryState.MANUAL_REVIEW);
            } else if (bucket == FailureBucket.FRAUD_RISK) {
                event.setRecoveryState(RecoveryState.MANUAL_REVIEW);
            } else {
                event.setRecoveryState(RecoveryState.ACTION_TAKEN);
            }
            repository.save(event);

            RecoveryActionLog actionLog = RecoveryActionLog.builder()
                    .eventId(event.getEventId())
                    .predictedBucket(bucket)
                    .confidenceScore(confidence)
                    .actionTaken(action.name())
                    .actionTimestamp(event.getFailureTimestamp().plusMinutes(1))
                    .channel(bucket == FailureBucket.FRAUD_RISK ? Channel.NONE : mapActionToChannel(action))
                    .reasoningText(buildSeedReasoning(event, bucket))
                    .build();
            actionLogRepository.save(actionLog);

            boolean shouldRecover = shouldSimulateRecovery(bucket, confidence, i);
            if (shouldRecover && bucket != FailureBucket.FRAUD_RISK && confidence >= 0.6) {
                event.setRecoveryState(RecoveryState.SUCCESS);
                repository.save(event);

                OutcomeTracking outcome = OutcomeTracking.builder()
                        .eventId(event.getEventId())
                        .retrySuccess(true)
                        .retryTimestamp(event.getFailureTimestamp().plusMinutes(2 + random.nextInt(30)))
                        .attemptsBeforeSuccess(1 + random.nextInt(2))
                        .stoppedReason(StoppedReason.PAID)
                        .build();
                outcomeRepository.save(outcome);
                recoveredCount++;
            } else if (bucket != FailureBucket.FRAUD_RISK && confidence >= 0.6 && random.nextDouble() < 0.15) {
                event.setRecoveryState(RecoveryState.MAX_ATTEMPTS_REACHED);
                repository.save(event);

                OutcomeTracking outcome = OutcomeTracking.builder()
                        .eventId(event.getEventId())
                        .retrySuccess(false)
                        .retryTimestamp(event.getFailureTimestamp().plusHours(2))
                        .attemptsBeforeSuccess(3)
                        .stoppedReason(StoppedReason.MAX_ATTEMPTS)
                        .build();
                outcomeRepository.save(outcome);
            }
        }
        log.info("Recovery outcomes: {}/{} events recovered successfully.", recoveredCount, events.size());
    }

    private boolean shouldSimulateRecovery(FailureBucket bucket, double confidence, int index) {
        if (confidence < 0.6) return false;
        return switch (bucket) {
            case TECHNICAL_FAILURE -> random.nextDouble() < 0.70;
            case USER_ERROR -> random.nextDouble() < 0.60;
            case BANK_DECLINE -> random.nextDouble() < 0.30;
            case INSUFFICIENT_FUNDS -> random.nextDouble() < 0.20;
            case FRAUD_RISK -> false;
        };
    }

    private FailureBucket inferBucket(PaymentFailureEvent event) {
        if (event.getRiskScore() > 0.7 || "HIGH_RISK_SCORE".equals(event.getErrorCode()))
            return FailureBucket.FRAUD_RISK;
        if ("INSUFFICIENT_FUNDS_ERROR".equals(event.getErrorCode()))
            return FailureBucket.INSUFFICIENT_FUNDS;
        if (List.of("OTP_INCORRECT", "CVV_MISMATCH", "SESSION_EXPIRED", "BAD_REQUEST_ERROR")
                .contains(event.getErrorCode()))
            return FailureBucket.USER_ERROR;
        if (List.of("GATEWAY_ERROR", "SERVER_ERROR", "NETWORK_TIMEOUT").contains(event.getErrorCode()))
            return FailureBucket.TECHNICAL_FAILURE;
        return FailureBucket.BANK_DECLINE;
    }

    private double inferConfidence(PaymentFailureEvent event, FailureBucket bucket) {
        boolean hasConflict = false;
        if (bucket == FailureBucket.USER_ERROR &&
                (event.getNetworkSignal() == NetworkSignal.POOR || event.getNetworkSignal() == NetworkSignal.DROPPED))
            hasConflict = true;
        if (bucket == FailureBucket.TECHNICAL_FAILURE && event.getOtpAttempts() != null && event.getOtpAttempts() > 0)
            hasConflict = true;
        if (bucket == FailureBucket.BANK_DECLINE && event.getRiskScore() > 0.5)
            hasConflict = true;

        if (hasConflict) return 0.40 + random.nextDouble() * 0.18;
        return 0.70 + random.nextDouble() * 0.25;
    }

    private RecommendedAction mapBucketToAction(FailureBucket bucket) {
        return switch (bucket) {
            case BANK_DECLINE -> RecommendedAction.WHATSAPP_ALTERNATE_METHOD;
            case USER_ERROR -> RecommendedAction.WHATSAPP_RETRY_NUDGE;
            case TECHNICAL_FAILURE -> RecommendedAction.SILENT_AUTO_RETRY;
            case INSUFFICIENT_FUNDS -> RecommendedAction.SCHEDULE_PAYDAY_REMINDER;
            case FRAUD_RISK -> RecommendedAction.MANUAL_REVIEW_NO_ACTION;
        };
    }

    private Channel mapActionToChannel(RecommendedAction action) {
        return switch (action) {
            case WHATSAPP_ALTERNATE_METHOD, WHATSAPP_RETRY_NUDGE, SCHEDULE_PAYDAY_REMINDER -> Channel.WHATSAPP;
            case SILENT_AUTO_RETRY -> Channel.SILENT_RETRY;
            case MANUAL_REVIEW_NO_ACTION -> Channel.NONE;
        };
    }

    private String buildSeedReasoning(PaymentFailureEvent event, FailureBucket bucket) {
        return String.format("error_code=%s, payment_method=%s, risk_score=%.2f, network_signal=%s → classified as %s",
                event.getErrorCode(), event.getPaymentMethod(), event.getRiskScore(),
                event.getNetworkSignal(), bucket.name());
    }

    private PaymentFailureEvent createBankDeclineEvent(int index) {
        String[] bankErrors = {"PAYMENT_DECLINED", "ISSUER_UNAVAILABLE"};
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                .customerId("cust_" + (1000 + index))
                .amount(randomAmount(500, 25000))
                .paymentMethod(randomEnum(PaymentMethod.class))
                .errorCode(bankErrors[index % bankErrors.length])
                .failureTimestamp(randomTimestamp())
                .timeOfDay(TIMES_OF_DAY[index % TIMES_OF_DAY.length])
                .retryCount(random.nextInt(2))
                .deviceType(DEVICE_TYPES[index % DEVICE_TYPES.length])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(null)
                .riskScore(randomDouble(0.05, 0.3))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private PaymentFailureEvent createUserErrorEvent(int index) {
        String[] userErrors = {"OTP_INCORRECT", "CVV_MISMATCH", "SESSION_EXPIRED", "BAD_REQUEST_ERROR"};
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                .customerId("cust_" + (2000 + index))
                .amount(randomAmount(100, 15000))
                .paymentMethod(index % 3 == 0 ? PaymentMethod.CARD : PaymentMethod.UPI)
                .errorCode(userErrors[index % userErrors.length])
                .failureTimestamp(randomTimestamp())
                .timeOfDay(TIMES_OF_DAY[index % TIMES_OF_DAY.length])
                .retryCount(random.nextInt(3) + 1)
                .deviceType(DEVICE_TYPES[index % DEVICE_TYPES.length])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(random.nextInt(3) + 2)
                .riskScore(randomDouble(0.1, 0.4))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private PaymentFailureEvent createTechnicalFailureEvent(int index) {
        String[] techErrors = {"GATEWAY_ERROR", "SERVER_ERROR", "NETWORK_TIMEOUT"};
        NetworkSignal[] poorSignals = {NetworkSignal.POOR, NetworkSignal.DROPPED};
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                .customerId("cust_" + (3000 + index))
                .amount(randomAmount(200, 50000))
                .paymentMethod(randomEnum(PaymentMethod.class))
                .errorCode(techErrors[index % techErrors.length])
                .failureTimestamp(randomTimestamp())
                .timeOfDay(TIMES_OF_DAY[index % TIMES_OF_DAY.length])
                .retryCount(random.nextInt(2))
                .deviceType(DEVICE_TYPES[index % DEVICE_TYPES.length])
                .networkSignal(poorSignals[index % poorSignals.length])
                .otpAttempts(null)
                .riskScore(randomDouble(0.05, 0.25))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private PaymentFailureEvent createInsufficientFundsEvent(int index) {
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                .customerId("cust_" + (4000 + index))
                .amount(randomAmount(5000, 50000))
                .paymentMethod(index % 2 == 0 ? PaymentMethod.CARD : PaymentMethod.NETBANKING)
                .errorCode("INSUFFICIENT_FUNDS_ERROR")
                .failureTimestamp(randomTimestamp())
                .timeOfDay(TIMES_OF_DAY[index % TIMES_OF_DAY.length])
                .retryCount(0)
                .deviceType(DEVICE_TYPES[index % DEVICE_TYPES.length])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(null)
                .riskScore(randomDouble(0.05, 0.2))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private PaymentFailureEvent createFraudRiskEvent(int index) {
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                .customerId("cust_" + (5000 + index))
                .amount(randomAmount(10000, 50000))
                .paymentMethod(PaymentMethod.values()[index % PaymentMethod.values().length])
                .errorCode("HIGH_RISK_SCORE")
                .failureTimestamp(randomTimestamp())
                .timeOfDay("late_night")
                .retryCount(random.nextInt(4) + 3)
                .deviceType(DEVICE_TYPES[index % DEVICE_TYPES.length])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(null)
                .riskScore(randomDouble(0.75, 0.98))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private PaymentFailureEvent createAmbiguousEvent(int index) {
        // Intentionally messy: conflicting signals between buckets
        return switch (index % 5) {
            case 0 -> // Technical error code + short session (looks like user error OR tech)
                    PaymentFailureEvent.builder()
                            .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                            .customerId("cust_" + (6000 + index))
                            .amount(randomAmount(100, 30000))
                            .paymentMethod(PaymentMethod.UPI)
                            .errorCode("GATEWAY_ERROR")
                            .failureTimestamp(randomTimestamp())
                            .timeOfDay("evening")
                            .retryCount(2)
                            .deviceType("mobile")
                            .networkSignal(NetworkSignal.GOOD) // good network but gateway error
                            .otpAttempts(1)
                            .riskScore(randomDouble(0.2, 0.5))
                            .recoveryState(RecoveryState.FAILED)
                            .nudgeCount(0)
                            .build();
            case 1 -> // High risk score + clear user error pattern
                    PaymentFailureEvent.builder()
                            .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                            .customerId("cust_" + (6000 + index))
                            .amount(randomAmount(500, 5000))
                            .paymentMethod(PaymentMethod.CARD)
                            .errorCode("CVV_MISMATCH")
                            .failureTimestamp(randomTimestamp())
                            .timeOfDay("afternoon")
                            .retryCount(1)
                            .deviceType("desktop")
                            .networkSignal(NetworkSignal.GOOD)
                            .otpAttempts(3)
                            .riskScore(randomDouble(0.6, 0.75)) // borderline risk score
                            .recoveryState(RecoveryState.FAILED)
                            .nudgeCount(0)
                            .build();
            case 2 -> // Poor network + OTP incorrect (user error or tech?)
                    PaymentFailureEvent.builder()
                            .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                            .customerId("cust_" + (6000 + index))
                            .amount(randomAmount(1000, 20000))
                            .paymentMethod(PaymentMethod.NETBANKING)
                            .errorCode("OTP_INCORRECT")
                            .failureTimestamp(randomTimestamp())
                            .timeOfDay("night")
                            .retryCount(2)
                            .deviceType("mobile")
                            .networkSignal(NetworkSignal.POOR) // poor network but OTP error
                            .otpAttempts(2)
                            .riskScore(randomDouble(0.15, 0.4))
                            .recoveryState(RecoveryState.FAILED)
                            .nudgeCount(0)
                            .build();
            case 3 -> // Payment declined + insufficient funds-like amount
                    PaymentFailureEvent.builder()
                            .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                            .customerId("cust_" + (6000 + index))
                            .amount(randomAmount(20000, 50000))
                            .paymentMethod(PaymentMethod.CARD)
                            .errorCode("PAYMENT_DECLINED")
                            .failureTimestamp(randomTimestamp())
                            .timeOfDay("morning")
                            .retryCount(0)
                            .deviceType("desktop")
                            .networkSignal(NetworkSignal.GOOD)
                            .otpAttempts(null)
                            .riskScore(randomDouble(0.3, 0.55))
                            .recoveryState(RecoveryState.FAILED)
                            .nudgeCount(0)
                            .build();
            default -> // Session expired + dropped network (could be either)
                    PaymentFailureEvent.builder()
                            .merchantId(MERCHANT_IDS[index % MERCHANT_IDS.length])
                            .customerId("cust_" + (6000 + index))
                            .amount(randomAmount(300, 10000))
                            .paymentMethod(PaymentMethod.WALLET)
                            .errorCode("SESSION_EXPIRED")
                            .failureTimestamp(randomTimestamp())
                            .timeOfDay("late_night")
                            .retryCount(1)
                            .deviceType("tablet")
                            .networkSignal(NetworkSignal.DROPPED) // dropped network + session expired
                            .otpAttempts(0)
                            .riskScore(randomDouble(0.1, 0.35))
                            .recoveryState(RecoveryState.FAILED)
                            .nudgeCount(0)
                            .build();
        };
    }

    private BigDecimal randomAmount(int min, int max) {
        double amount = min + random.nextDouble() * (max - min);
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
    }

    private double randomDouble(double min, double max) {
        double val = min + random.nextDouble() * (max - min);
        return Math.round(val * 100.0) / 100.0;
    }

    private LocalDateTime randomTimestamp() {
        int daysAgo = random.nextInt(30);
        int hour = random.nextInt(24);
        int minute = random.nextInt(60);
        return LocalDateTime.now().minusDays(daysAgo).withHour(hour).withMinute(minute);
    }

    private <T extends Enum<T>> T randomEnum(Class<T> enumClass) {
        T[] values = enumClass.getEnumConstants();
        return values[random.nextInt(values.length)];
    }
}
