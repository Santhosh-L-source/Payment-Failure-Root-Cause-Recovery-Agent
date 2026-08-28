package com.razorpay.recovery.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.razorpay.recovery.dto.ClassificationResult;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.enums.FailureBucket;
import com.razorpay.recovery.enums.RecommendedAction;
import com.razorpay.recovery.exception.TransientApiException;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

@Service
public class GroqApiClient {

    private static final Logger log = LoggerFactory.getLogger(GroqApiClient.class);
    private static final String GROQ_API_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String MODEL = "llama-3.3-70b-versatile";
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json");

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final boolean available;

    private static final String SYSTEM_PROMPT = """
            You are a payment failure diagnosis engine for a fintech recovery system.
            Your job is to classify why a payment failed based on structured event data,
            and justify your classification with specific evidence from the input fields.

            You must classify every event into exactly ONE of these five buckets:

            1. BANK_DECLINE - Issuer-side rejection. Signals: decline codes indicating
               issuer refusal (PAYMENT_DECLINED, ISSUER_UNAVAILABLE), no user-input errors,
               retry_count is low, otp_attempts is null or 0.

            2. USER_ERROR - Customer-side mistake. Signals: wrong OTP entered, wrong CVV,
               session timeout, otp_attempts > 1, short time-to-failure after payment start.
               Error codes: OTP_INCORRECT, CVV_MISMATCH, SESSION_EXPIRED, BAD_REQUEST_ERROR.

            3. TECHNICAL_FAILURE - Infrastructure issue. Signals: gateway timeout,
               network_signal is "poor" or "dropped", high latency, no user error markers.
               Error codes: GATEWAY_ERROR, SERVER_ERROR, NETWORK_TIMEOUT.

            4. INSUFFICIENT_FUNDS - Balance-related decline. Signals: explicit low-balance
               decline code (INSUFFICIENT_FUNDS_ERROR).

            5. FRAUD_RISK - Suspicious activity. Signals: risk_score above 0.7, high velocity
               (multiple failed attempts across different payment methods in short time window).
               Error codes: HIGH_RISK_SCORE.

            RULES:
            - If evidence is ambiguous or conflicting between two buckets, choose the bucket
              with stronger signal match and set confidence_score below 0.6.
            - Never classify as FRAUD_RISK unless risk_score or velocity data explicitly
              supports it — do not infer fraud from ambiguity alone.
            - Your reasoning_text must cite the SPECIFIC field values that drove your
              decision, not a generic explanation.
            - Output ONLY valid JSON. No preamble, no markdown, no explanation outside the
              JSON object.

            Output schema:
            {
              "predicted_bucket": "BANK_DECLINE" | "USER_ERROR" | "TECHNICAL_FAILURE" | "INSUFFICIENT_FUNDS" | "FRAUD_RISK",
              "confidence_score": <float 0.0-1.0>,
              "reasoning_text": "<one to two sentences citing specific field values>",
              "recommended_action": "WHATSAPP_ALTERNATE_METHOD" | "WHATSAPP_RETRY_NUDGE" | "SILENT_AUTO_RETRY" | "SCHEDULE_PAYDAY_REMINDER" | "MANUAL_REVIEW_NO_ACTION"
            }""";

    public GroqApiClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        String key = System.getenv("GROQ_API_KEY");
        if (key == null || key.isBlank()) {
            key = System.getProperty("GROQ_API_KEY");
        }
        this.apiKey = key;
        this.available = apiKey != null && !apiKey.isBlank() && !apiKey.contains("your-key-here");
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build();

        if (available) {
            log.info("GroqApiClient initialized (LLM mode, model={})", MODEL);
        } else {
            log.info("GroqApiClient unavailable — no GROQ_API_KEY configured");
        }
    }

    public boolean isAvailable() {
        return available;
    }

    @Retryable(
            retryFor = TransientApiException.class,
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public ClassificationResult classifyWithLlm(PaymentFailureEvent event) {
        String userPrompt = buildUserPrompt(event);
        try {
            String responseBody = callGroqApi(userPrompt);
            ClassificationResult result = parseResponse(responseBody);
            log.info("[classify] LLM result: bucket={}, confidence={}", result.predictedBucket(), result.confidenceScore());
            return result;
        } catch (SocketTimeoutException e) {
            throw new TransientApiException("Groq API timeout", e);
        } catch (IOException e) {
            if (e.getMessage() != null && (e.getMessage().contains("5") || e.getMessage().contains("429"))) {
                throw new TransientApiException("Groq API transient error: " + e.getMessage(), e);
            }
            throw new RuntimeException("Groq API non-retryable error: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new RuntimeException("Classification parsing failed: " + e.getMessage(), e);
        }
    }

    @Recover
    public ClassificationResult recoverFromRetry(TransientApiException e, PaymentFailureEvent event) {
        log.warn("[classify] All LLM retries exhausted for event {}: {}", event.getEventId(), e.getMessage());
        return null;
    }

    private String buildUserPrompt(PaymentFailureEvent event) {
        return String.format("""
                Classify this payment failure event:

                error_code: %s
                payment_method: %s
                amount: %s
                time_of_day: %s
                retry_count: %d
                otp_attempts: %s
                network_signal: %s
                risk_score: %.2f
                device_type: %s

                Return the classification JSON as specified.""",
                event.getErrorCode(),
                event.getPaymentMethod(),
                event.getAmount(),
                event.getTimeOfDay(),
                event.getRetryCount(),
                event.getOtpAttempts() != null ? event.getOtpAttempts().toString() : "null",
                event.getNetworkSignal(),
                event.getRiskScore(),
                event.getDeviceType()
        );
    }

    private String callGroqApi(String userPrompt) throws IOException {
        String requestBody = String.format("""
                {
                  "model": "%s",
                  "temperature": 0.1,
                  "max_tokens": 1024,
                  "response_format": {"type": "json_object"},
                  "messages": [
                    {
                      "role": "system",
                      "content": %s
                    },
                    {
                      "role": "user",
                      "content": %s
                    }
                  ]
                }""",
                MODEL,
                objectMapper.writeValueAsString(SYSTEM_PROMPT),
                objectMapper.writeValueAsString(userPrompt)
        );

        Request request = new Request.Builder()
                .url(GROQ_API_URL)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(requestBody, JSON_MEDIA))
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            int code = response.code();
            if (!response.isSuccessful()) {
                String body = response.body() != null ? response.body().string() : "no body";
                if (code == 429 || code >= 500) {
                    throw new TransientApiException("Groq API returned " + code + ": " + body, code);
                }
                throw new IOException("Groq API returned " + code + " (non-retryable): " + body);
            }
            return response.body().string();
        }
    }

    private ClassificationResult parseResponse(String responseBody) throws Exception {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode choices = root.get("choices");

        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            throw new IllegalStateException("Unexpected API response structure");
        }

        String text = choices.get(0).get("message").get("content").asText();
        String cleanedText = text.strip();
        if (cleanedText.startsWith("```")) {
            cleanedText = cleanedText.replaceAll("^```json?\\s*", "").replaceAll("```$", "").strip();
        }

        JsonNode classification = objectMapper.readTree(cleanedText);

        return new ClassificationResult(
                FailureBucket.valueOf(classification.get("predicted_bucket").asText()),
                classification.get("confidence_score").asDouble(),
                classification.get("reasoning_text").asText(),
                RecommendedAction.valueOf(classification.get("recommended_action").asText())
        );
    }
}
