package com.razorpay.recovery.service;

import com.razorpay.recovery.config.RecoveryProperties;
import com.razorpay.recovery.dto.ClassificationResult;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.enums.FailureBucket;
import com.razorpay.recovery.enums.NetworkSignal;
import com.razorpay.recovery.enums.RecommendedAction;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class ClassificationService {

    private static final Logger log = LoggerFactory.getLogger(ClassificationService.class);

    private final GroqApiClient groqApiClient;
    private final CircuitBreaker circuitBreaker;
    private final RecoveryProperties properties;

    private static final Set<String> BANK_DECLINE_CODES = Set.of("PAYMENT_DECLINED", "ISSUER_UNAVAILABLE");
    private static final Set<String> USER_ERROR_CODES = Set.of("OTP_INCORRECT", "CVV_MISMATCH", "SESSION_EXPIRED", "BAD_REQUEST_ERROR");
    private static final Set<String> TECHNICAL_CODES = Set.of("GATEWAY_ERROR", "SERVER_ERROR", "NETWORK_TIMEOUT");

    public ClassificationService(GroqApiClient groqApiClient, CircuitBreaker groqCircuitBreaker, RecoveryProperties properties) {
        this.groqApiClient = groqApiClient;
        this.circuitBreaker = groqCircuitBreaker;
        this.properties = properties;

        if (groqApiClient.isAvailable()) {
            log.info("ClassificationService initialized with Groq API (LLM mode)");
        } else {
            log.info("ClassificationService initialized with rule-based classifier (no GROQ_API_KEY configured)");
        }
    }

    public ClassificationResult classify(PaymentFailureEvent event) {
        MDC.put("eventId", event.getEventId().toString());
        try {
            return circuitBreaker.executeSupplier(() -> doClassify(event));
        } catch (CallNotPermittedException e) {
            log.warn("[classify] Circuit breaker OPEN — fast-failing to manual review");
            return new ClassificationResult(
                    FailureBucket.TECHNICAL_FAILURE,
                    0.0,
                    "Classification unavailable — circuit breaker open, routing to manual review",
                    RecommendedAction.MANUAL_REVIEW_NO_ACTION
            );
        } catch (Exception e) {
            log.error("[classify] Classification failed, falling back to rules: {}", e.getMessage());
            return classifyWithRules(event);
        } finally {
            MDC.remove("eventId");
        }
    }

    private ClassificationResult doClassify(PaymentFailureEvent event) {
        if (!groqApiClient.isAvailable()) {
            return classifyWithRules(event);
        }
        ClassificationResult llmResult = groqApiClient.classifyWithLlm(event);
        if (llmResult == null) {
            log.warn("[classify] LLM returned null (retries exhausted), falling back to rules");
            return classifyWithRules(event);
        }
        return llmResult;
    }

    public CircuitBreaker getCircuitBreaker() {
        return circuitBreaker;
    }

    ClassificationResult classifyWithRules(PaymentFailureEvent event) {
        String errorCode = event.getErrorCode();
        double riskScore = event.getRiskScore();
        Integer otpAttempts = event.getOtpAttempts();
        NetworkSignal network = event.getNetworkSignal();
        int retryCount = event.getRetryCount();

        if (riskScore > 0.7 || "HIGH_RISK_SCORE".equals(errorCode)) {
            return new ClassificationResult(
                    FailureBucket.FRAUD_RISK,
                    Math.min(0.95, 0.6 + riskScore * 0.3),
                    String.format("risk_score=%.2f exceeds 0.7 threshold, error_code=%s indicates fraud-flagged transaction", riskScore, errorCode),
                    RecommendedAction.MANUAL_REVIEW_NO_ACTION
            );
        }

        if ("INSUFFICIENT_FUNDS_ERROR".equals(errorCode)) {
            return new ClassificationResult(
                    FailureBucket.INSUFFICIENT_FUNDS,
                    0.92,
                    String.format("error_code=INSUFFICIENT_FUNDS_ERROR is explicit low-balance decline, amount=%s, network_signal=%s (no technical issues)", event.getAmount(), network),
                    RecommendedAction.SCHEDULE_PAYDAY_REMINDER
            );
        }

        if (USER_ERROR_CODES.contains(errorCode)) {
            boolean hasOtpIssue = otpAttempts != null && otpAttempts > 1;
            boolean hasNetworkConflict = network == NetworkSignal.POOR || network == NetworkSignal.DROPPED;

            if (hasNetworkConflict) {
                return new ClassificationResult(
                        FailureBucket.USER_ERROR,
                        0.52,
                        String.format("error_code=%s suggests user error (otp_attempts=%s) but network_signal=%s introduces ambiguity — possible technical cause", errorCode, otpAttempts, network),
                        RecommendedAction.WHATSAPP_RETRY_NUDGE
                );
            }

            double confidence = hasOtpIssue ? 0.88 : 0.78;
            return new ClassificationResult(
                    FailureBucket.USER_ERROR,
                    confidence,
                    String.format("error_code=%s with otp_attempts=%s and network_signal=%s confirms customer-side mistake, retry_count=%d", errorCode, otpAttempts, network, retryCount),
                    RecommendedAction.WHATSAPP_RETRY_NUDGE
            );
        }

        if (TECHNICAL_CODES.contains(errorCode)) {
            boolean hasNetworkIssue = network == NetworkSignal.POOR || network == NetworkSignal.DROPPED;

            if (!hasNetworkIssue && (otpAttempts != null && otpAttempts > 0)) {
                return new ClassificationResult(
                        FailureBucket.TECHNICAL_FAILURE,
                        0.55,
                        String.format("error_code=%s indicates infrastructure issue but otp_attempts=%d with network_signal=GOOD suggests possible user-side timing issue", errorCode, otpAttempts),
                        RecommendedAction.SILENT_AUTO_RETRY
                );
            }

            double confidence = hasNetworkIssue ? 0.90 : 0.72;
            return new ClassificationResult(
                    FailureBucket.TECHNICAL_FAILURE,
                    confidence,
                    String.format("error_code=%s with network_signal=%s, otp_attempts=%s — infrastructure-side failure, no user error markers", errorCode, network, otpAttempts),
                    RecommendedAction.SILENT_AUTO_RETRY
            );
        }

        if (BANK_DECLINE_CODES.contains(errorCode)) {
            boolean hasAmbiguousRisk = riskScore > 0.5;
            if (hasAmbiguousRisk) {
                return new ClassificationResult(
                        FailureBucket.BANK_DECLINE,
                        0.58,
                        String.format("error_code=%s suggests issuer decline but risk_score=%.2f is elevated — could indicate fraud-adjacent block", errorCode, riskScore),
                        RecommendedAction.WHATSAPP_ALTERNATE_METHOD
                );
            }

            return new ClassificationResult(
                    FailureBucket.BANK_DECLINE,
                    0.85,
                    String.format("error_code=%s with retry_count=%d, otp_attempts=%s, risk_score=%.2f — issuer-side refusal with no user-input errors", errorCode, retryCount, otpAttempts, riskScore),
                    RecommendedAction.WHATSAPP_ALTERNATE_METHOD
            );
        }

        return new ClassificationResult(
                FailureBucket.TECHNICAL_FAILURE,
                0.40,
                String.format("Unrecognized error_code=%s with risk_score=%.2f, network_signal=%s — cannot confidently classify, routing to manual review", errorCode, riskScore, network),
                RecommendedAction.MANUAL_REVIEW_NO_ACTION
        );
    }
}
