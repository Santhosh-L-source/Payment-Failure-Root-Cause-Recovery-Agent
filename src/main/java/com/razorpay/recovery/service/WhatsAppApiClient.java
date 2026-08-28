package com.razorpay.recovery.service;

import com.razorpay.recovery.exception.TransientApiException;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class WhatsAppApiClient {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppApiClient.class);
    private static final MediaType JSON_MEDIA = MediaType.parse("application/json");

    private final OkHttpClient httpClient;
    private final String whatsappToken;
    private final String phoneNumberId;

    public WhatsAppApiClient() {
        this.whatsappToken = System.getenv("WHATSAPP_TOKEN");
        this.phoneNumberId = System.getenv("PHONE_NUMBER_ID");
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    @Retryable(
            retryFor = TransientApiException.class,
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public boolean sendMessage(String requestBody, UUID eventId, String actionType) {
        MDC.put("eventId", eventId.toString());
        try {
            if (whatsappToken == null || whatsappToken.isBlank() || phoneNumberId == null || phoneNumberId.isBlank()) {
                log.info("[whatsapp] [SIMULATED] {} sent for event {}", actionType, eventId);
                return true;
            }

            String url = String.format("https://graph.facebook.com/v18.0/%s/messages", phoneNumberId);

            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer " + whatsappToken)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(requestBody, JSON_MEDIA))
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                int code = response.code();
                if (response.isSuccessful()) {
                    log.info("[whatsapp] {} sent successfully for event {}", actionType, eventId);
                    return true;
                }
                String body = response.body() != null ? response.body().string() : "no body";
                if (code == 429 || code >= 500) {
                    throw new TransientApiException("WhatsApp API returned " + code + ": " + body, code);
                }
                log.error("[whatsapp] Non-retryable failure for event {}: {} - {}", eventId, code, body);
                return false;
            }
        } catch (SocketTimeoutException e) {
            throw new TransientApiException("WhatsApp API timeout", e);
        } catch (TransientApiException e) {
            throw e;
        } catch (IOException e) {
            log.error("[whatsapp] IO error for event {}: {}", eventId, e.getMessage());
            return false;
        } finally {
            MDC.remove("eventId");
        }
    }

    @Recover
    public boolean recoverFromRetry(TransientApiException e, String requestBody, UUID eventId, String actionType) {
        log.warn("[whatsapp] All retries exhausted for {} on event {}: {}", actionType, eventId, e.getMessage());
        return false;
    }
}
