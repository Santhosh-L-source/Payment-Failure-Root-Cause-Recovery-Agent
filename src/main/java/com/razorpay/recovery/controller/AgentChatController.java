package com.razorpay.recovery.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.enums.FailureBucket;
import com.razorpay.recovery.enums.PaymentMethod;
import com.razorpay.recovery.enums.RecoveryState;
import com.razorpay.recovery.repository.OutcomeTrackingRepository;
import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.repository.RecoveryActionLogRepository;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/agent")
public class AgentChatController {

    private static final Logger log = LoggerFactory.getLogger(AgentChatController.class);
    private static final String GROQ_API_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String MODEL = "llama-3.3-70b-versatile";
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json");

    private static final String SYSTEM_PROMPT = """
            You are a payment recovery agent assistant for a fintech platform.
            Answer merchant questions about their payment failures using the data provided.
            Be specific — cite event counts, error codes, amounts, recovery rates.
            Keep answers concise (2-3 sentences max).
            If suggesting an action, be direct and actionable.
            Format amounts in INR (₹). Use plain language, no jargon.
            """;

    private final PaymentFailureEventRepository eventRepository;
    private final RecoveryActionLogRepository actionLogRepository;
    private final OutcomeTrackingRepository outcomeRepository;
    private final ObjectMapper objectMapper;
    private final OkHttpClient httpClient;
    private final String apiKey;

    public AgentChatController(
            PaymentFailureEventRepository eventRepository,
            RecoveryActionLogRepository actionLogRepository,
            OutcomeTrackingRepository outcomeRepository,
            ObjectMapper objectMapper) {
        this.eventRepository = eventRepository;
        this.actionLogRepository = actionLogRepository;
        this.outcomeRepository = outcomeRepository;
        this.objectMapper = objectMapper;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build();

        String key = System.getenv("GROQ_API_KEY");
        if (key == null || key.isBlank()) {
            key = System.getProperty("GROQ_API_KEY");
        }
        this.apiKey = key;
    }

    @PostMapping("/chat")
    public ResponseEntity<Map<String, Object>> chat(@RequestBody Map<String, String> request) {
        String message = request.get("message");
        if (message == null || message.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Message is required"));
        }

        Map<String, Object> dataContext = buildDataContext(message);
        String reply = generateReply(message, dataContext);

        Map<String, Object> response = new HashMap<>();
        response.put("reply", reply);
        response.put("dataContext", dataContext);

        return ResponseEntity.ok(response);
    }

    private Map<String, Object> buildDataContext(String message) {
        String lower = message.toLowerCase();
        Map<String, Object> context = new HashMap<>();

        if (containsAny(lower, "upi", "card", "netbanking", "wallet")) {
            PaymentMethod method = detectPaymentMethod(lower);
            if (method != null) {
                List<PaymentFailureEvent> events = eventRepository.findByPaymentMethod(method);
                context.put("queryType", "payment_method_filter");
                context.put("paymentMethod", method.name());
                context.put("totalEvents", events.size());
                context.put("errorCodes", events.stream()
                        .collect(Collectors.groupingBy(PaymentFailureEvent::getErrorCode, Collectors.counting())));
                context.put("totalAmount", events.stream()
                        .map(e -> e.getAmount().doubleValue()).reduce(0.0, Double::sum));
                context.put("states", events.stream()
                        .collect(Collectors.groupingBy(e -> e.getRecoveryState().name(), Collectors.counting())));
            }
        } else if (containsAny(lower, "risk", "fraud", "suspicious")) {
            List<RecoveryActionLog> fraudActions = actionLogRepository.findByPredictedBucket(FailureBucket.FRAUD_RISK);
            List<PaymentFailureEvent> fraudEvents = eventRepository.findByRecoveryState(RecoveryState.MANUAL_REVIEW);
            context.put("queryType", "fraud_analysis");
            context.put("fraudFlaggedCount", fraudActions.size());
            context.put("manualReviewCount", fraudEvents.size());
            context.put("highRiskEvents", fraudEvents.stream().limit(5)
                    .map(e -> Map.of(
                            "eventId", e.getEventId().toString(),
                            "amount", e.getAmount(),
                            "riskScore", e.getRiskScore(),
                            "errorCode", e.getErrorCode(),
                            "customerId", e.getCustomerId()))
                    .toList());
        } else if (containsAny(lower, "recover", "success", "rate", "working")) {
            long total = eventRepository.count();
            long recovered = outcomeRepository.countByRetrySuccess(true);
            List<RecoveryActionLog> allActions = actionLogRepository.findAll();
            Map<String, Long> bucketCounts = allActions.stream()
                    .collect(Collectors.groupingBy(a -> a.getPredictedBucket().name(), Collectors.counting()));
            context.put("queryType", "recovery_metrics");
            context.put("totalEvents", total);
            context.put("recoveredEvents", recovered);
            context.put("recoveryRate", total > 0 ? Math.round((double) recovered / total * 100.0) / 100.0 : 0);
            context.put("bucketDistribution", bucketCounts);
        } else if (containsAny(lower, "follow", "customer", "pending", "action")) {
            List<PaymentFailureEvent> pending = eventRepository.findByRecoveryState(RecoveryState.ACTION_TAKEN);
            context.put("queryType", "pending_followups");
            context.put("pendingCount", pending.size());
            context.put("pendingEvents", pending.stream().limit(10)
                    .map(e -> Map.of(
                            "eventId", e.getEventId().toString(),
                            "customerId", e.getCustomerId(),
                            "amount", e.getAmount(),
                            "errorCode", e.getErrorCode(),
                            "nudgeCount", e.getNudgeCount()))
                    .toList());
        } else {
            long total = eventRepository.count();
            long recovered = outcomeRepository.countByRetrySuccess(true);
            long manualReview = eventRepository.countByRecoveryState(RecoveryState.MANUAL_REVIEW);
            List<RecoveryActionLog> allActions = actionLogRepository.findAll();
            Map<String, Long> bucketCounts = allActions.stream()
                    .collect(Collectors.groupingBy(a -> a.getPredictedBucket().name(), Collectors.counting()));
            Map<String, Long> errorCounts = eventRepository.findAll().stream()
                    .collect(Collectors.groupingBy(PaymentFailureEvent::getErrorCode, Collectors.counting()));
            context.put("queryType", "overall_summary");
            context.put("totalEvents", total);
            context.put("recoveredEvents", recovered);
            context.put("manualReviewCount", manualReview);
            context.put("bucketDistribution", bucketCounts);
            context.put("topErrorCodes", errorCounts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .limit(5)
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new)));
        }

        return context;
    }

    private String generateReply(String message, Map<String, Object> dataContext) {
        if (apiKey == null || apiKey.isBlank() || apiKey.contains("your-key-here")) {
            return generateFallbackReply(dataContext);
        }

        try {
            String dataJson = objectMapper.writeValueAsString(dataContext);
            String userContent = String.format("Merchant question: %s\n\nRelevant data from the system:\n%s", message, dataJson);

            String requestBody = String.format("""
                    {
                      "model": "%s",
                      "temperature": 0.3,
                      "max_tokens": 300,
                      "messages": [
                        {"role": "system", "content": %s},
                        {"role": "user", "content": %s}
                      ]
                    }""",
                    MODEL,
                    objectMapper.writeValueAsString(SYSTEM_PROMPT),
                    objectMapper.writeValueAsString(userContent)
            );

            Request request = new Request.Builder()
                    .url(GROQ_API_URL)
                    .addHeader("Authorization", "Bearer " + apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(okhttp3.RequestBody.create(requestBody, JSON_MEDIA))
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    log.error("Groq API error in chat: {}", response.code());
                    return generateFallbackReply(dataContext);
                }

                JsonNode root = objectMapper.readTree(response.body().string());
                return root.get("choices").get(0).get("message").get("content").asText();
            }
        } catch (IOException e) {
            log.error("Chat API call failed: {}", e.getMessage());
            return generateFallbackReply(dataContext);
        }
    }

    private String generateFallbackReply(Map<String, Object> dataContext) {
        String queryType = (String) dataContext.getOrDefault("queryType", "unknown");
        return switch (queryType) {
            case "payment_method_filter" ->
                    String.format("Found %s events for %s payments. Check the error code distribution in the data context for details.",
                            dataContext.get("totalEvents"), dataContext.get("paymentMethod"));
            case "fraud_analysis" ->
                    String.format("Currently %s events flagged as fraud and %s in manual review. Review the high-risk events list for actionable items.",
                            dataContext.get("fraudFlaggedCount"), dataContext.get("manualReviewCount"));
            case "recovery_metrics" ->
                    String.format("Overall recovery rate is %.0f%% (%s recovered out of %s total events).",
                            ((Number) dataContext.get("recoveryRate")).doubleValue() * 100,
                            dataContext.get("recoveredEvents"), dataContext.get("totalEvents"));
            case "pending_followups" ->
                    String.format("%s customers have pending recovery actions. Review the list to identify high-value follow-ups.",
                            dataContext.get("pendingCount"));
            default ->
                    String.format("System has processed %s events total, with %s recovered and %s in manual review.",
                            dataContext.get("totalEvents"), dataContext.get("recoveredEvents"), dataContext.get("manualReviewCount"));
        };
    }

    private PaymentMethod detectPaymentMethod(String lower) {
        if (lower.contains("upi")) return PaymentMethod.UPI;
        if (lower.contains("card")) return PaymentMethod.CARD;
        if (lower.contains("netbanking")) return PaymentMethod.NETBANKING;
        if (lower.contains("wallet")) return PaymentMethod.WALLET;
        return null;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) return true;
        }
        return false;
    }
}
