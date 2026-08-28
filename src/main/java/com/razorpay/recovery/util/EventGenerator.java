package com.razorpay.recovery.util;

import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.enums.NetworkSignal;
import com.razorpay.recovery.enums.PaymentMethod;
import com.razorpay.recovery.enums.RecoveryState;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Random;

public class EventGenerator {

    private static final Random random = new Random();

    private static final String[] ERROR_CODES = {
            "BAD_REQUEST_ERROR", "GATEWAY_ERROR", "SERVER_ERROR", "PAYMENT_DECLINED",
            "INSUFFICIENT_FUNDS_ERROR", "OTP_INCORRECT", "SESSION_EXPIRED",
            "NETWORK_TIMEOUT", "HIGH_RISK_SCORE", "CVV_MISMATCH", "ISSUER_UNAVAILABLE"
    };

    private static final String[] DEVICE_TYPES = {"mobile", "desktop", "tablet"};
    private static final String[] TIMES_OF_DAY = {"morning", "afternoon", "evening", "night", "late_night"};
    private static final String[] MERCHANT_IDS = {"merch_001", "merch_002", "merch_003", "merch_004", "merch_005"};

    public static PaymentFailureEvent generateRandom() {
        int scenario = random.nextInt(6);
        return switch (scenario) {
            case 0 -> generateBankDecline();
            case 1 -> generateUserError();
            case 2 -> generateTechnicalFailure();
            case 3 -> generateInsufficientFunds();
            case 4 -> generateFraudRisk();
            default -> generateAmbiguous();
        };
    }

    private static PaymentFailureEvent generateBankDecline() {
        String[] bankErrors = {"PAYMENT_DECLINED", "ISSUER_UNAVAILABLE"};
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                .amount(randomAmount(500, 25000))
                .paymentMethod(randomEnum(PaymentMethod.class))
                .errorCode(bankErrors[random.nextInt(bankErrors.length)])
                .failureTimestamp(LocalDateTime.now())
                .timeOfDay(currentTimeOfDay())
                .retryCount(random.nextInt(2))
                .deviceType(DEVICE_TYPES[random.nextInt(DEVICE_TYPES.length)])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(null)
                .riskScore(randomDouble(0.05, 0.3))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private static PaymentFailureEvent generateUserError() {
        String[] userErrors = {"OTP_INCORRECT", "CVV_MISMATCH", "SESSION_EXPIRED", "BAD_REQUEST_ERROR"};
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                .amount(randomAmount(100, 15000))
                .paymentMethod(random.nextBoolean() ? PaymentMethod.CARD : PaymentMethod.UPI)
                .errorCode(userErrors[random.nextInt(userErrors.length)])
                .failureTimestamp(LocalDateTime.now())
                .timeOfDay(currentTimeOfDay())
                .retryCount(random.nextInt(3) + 1)
                .deviceType(DEVICE_TYPES[random.nextInt(DEVICE_TYPES.length)])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(random.nextInt(3) + 2)
                .riskScore(randomDouble(0.1, 0.4))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private static PaymentFailureEvent generateTechnicalFailure() {
        String[] techErrors = {"GATEWAY_ERROR", "SERVER_ERROR", "NETWORK_TIMEOUT"};
        NetworkSignal[] poorSignals = {NetworkSignal.POOR, NetworkSignal.DROPPED};
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                .amount(randomAmount(200, 50000))
                .paymentMethod(randomEnum(PaymentMethod.class))
                .errorCode(techErrors[random.nextInt(techErrors.length)])
                .failureTimestamp(LocalDateTime.now())
                .timeOfDay(currentTimeOfDay())
                .retryCount(random.nextInt(2))
                .deviceType(DEVICE_TYPES[random.nextInt(DEVICE_TYPES.length)])
                .networkSignal(poorSignals[random.nextInt(poorSignals.length)])
                .otpAttempts(null)
                .riskScore(randomDouble(0.05, 0.25))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private static PaymentFailureEvent generateInsufficientFunds() {
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                .amount(randomAmount(5000, 50000))
                .paymentMethod(random.nextBoolean() ? PaymentMethod.CARD : PaymentMethod.NETBANKING)
                .errorCode("INSUFFICIENT_FUNDS_ERROR")
                .failureTimestamp(LocalDateTime.now())
                .timeOfDay(currentTimeOfDay())
                .retryCount(0)
                .deviceType(DEVICE_TYPES[random.nextInt(DEVICE_TYPES.length)])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(null)
                .riskScore(randomDouble(0.05, 0.2))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private static PaymentFailureEvent generateFraudRisk() {
        return PaymentFailureEvent.builder()
                .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                .amount(randomAmount(10000, 50000))
                .paymentMethod(randomEnum(PaymentMethod.class))
                .errorCode("HIGH_RISK_SCORE")
                .failureTimestamp(LocalDateTime.now())
                .timeOfDay("late_night")
                .retryCount(random.nextInt(4) + 3)
                .deviceType(DEVICE_TYPES[random.nextInt(DEVICE_TYPES.length)])
                .networkSignal(NetworkSignal.GOOD)
                .otpAttempts(null)
                .riskScore(randomDouble(0.75, 0.98))
                .recoveryState(RecoveryState.FAILED)
                .nudgeCount(0)
                .build();
    }

    private static PaymentFailureEvent generateAmbiguous() {
        int variant = random.nextInt(3);
        return switch (variant) {
            case 0 -> PaymentFailureEvent.builder()
                    .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                    .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                    .amount(randomAmount(1000, 30000))
                    .paymentMethod(PaymentMethod.UPI)
                    .errorCode("GATEWAY_ERROR")
                    .failureTimestamp(LocalDateTime.now())
                    .timeOfDay(currentTimeOfDay())
                    .retryCount(2)
                    .deviceType("mobile")
                    .networkSignal(NetworkSignal.GOOD)
                    .otpAttempts(1)
                    .riskScore(randomDouble(0.2, 0.5))
                    .recoveryState(RecoveryState.FAILED)
                    .nudgeCount(0)
                    .build();
            case 1 -> PaymentFailureEvent.builder()
                    .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                    .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                    .amount(randomAmount(500, 5000))
                    .paymentMethod(PaymentMethod.CARD)
                    .errorCode("CVV_MISMATCH")
                    .failureTimestamp(LocalDateTime.now())
                    .timeOfDay(currentTimeOfDay())
                    .retryCount(1)
                    .deviceType("desktop")
                    .networkSignal(NetworkSignal.GOOD)
                    .otpAttempts(3)
                    .riskScore(randomDouble(0.6, 0.75))
                    .recoveryState(RecoveryState.FAILED)
                    .nudgeCount(0)
                    .build();
            default -> PaymentFailureEvent.builder()
                    .merchantId(MERCHANT_IDS[random.nextInt(MERCHANT_IDS.length)])
                    .customerId("cust_sim_" + (10000 + random.nextInt(90000)))
                    .amount(randomAmount(300, 10000))
                    .paymentMethod(PaymentMethod.WALLET)
                    .errorCode("SESSION_EXPIRED")
                    .failureTimestamp(LocalDateTime.now())
                    .timeOfDay(currentTimeOfDay())
                    .retryCount(1)
                    .deviceType("tablet")
                    .networkSignal(NetworkSignal.DROPPED)
                    .otpAttempts(0)
                    .riskScore(randomDouble(0.1, 0.35))
                    .recoveryState(RecoveryState.FAILED)
                    .nudgeCount(0)
                    .build();
        };
    }

    private static String currentTimeOfDay() {
        int hour = LocalDateTime.now().getHour();
        if (hour < 6) return "late_night";
        if (hour < 12) return "morning";
        if (hour < 17) return "afternoon";
        if (hour < 21) return "evening";
        return "night";
    }

    private static BigDecimal randomAmount(int min, int max) {
        double amount = min + random.nextDouble() * (max - min);
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
    }

    private static double randomDouble(double min, double max) {
        double val = min + random.nextDouble() * (max - min);
        return Math.round(val * 100.0) / 100.0;
    }

    private static <T extends Enum<T>> T randomEnum(Class<T> enumClass) {
        T[] values = enumClass.getEnumConstants();
        return values[random.nextInt(values.length)];
    }
}
