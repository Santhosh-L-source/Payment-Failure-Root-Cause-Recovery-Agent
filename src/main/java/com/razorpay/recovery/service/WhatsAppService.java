package com.razorpay.recovery.service;

import io.github.resilience4j.ratelimiter.RateLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class WhatsAppService {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppService.class);

    private final WhatsAppApiClient apiClient;
    private final RateLimiter rateLimiter;

    public WhatsAppService(WhatsAppApiClient apiClient, RateLimiter whatsappRateLimiter) {
        this.apiClient = apiClient;
        this.rateLimiter = whatsappRateLimiter;
    }

    public boolean sendAlternateMethodNudge(String customerPhone, UUID eventId, String amount) {
        String body = buildTemplateMessage(customerPhone, "alternate_payment_method", new String[]{
                amount,
                "https://pay.razorpay.com/retry/" + eventId
        });
        return sendWithRateLimit(body, eventId, "ALTERNATE_METHOD_NUDGE");
    }

    public boolean sendRetryNudge(String customerPhone, UUID eventId) {
        String body = buildTemplateMessage(customerPhone, "payment_retry_nudge", new String[]{
                "https://pay.razorpay.com/retry/" + eventId
        });
        return sendWithRateLimit(body, eventId, "RETRY_NUDGE");
    }

    public boolean sendPaydayReminder(String customerPhone, UUID eventId, String amount) {
        String body = buildTemplateMessage(customerPhone, "payday_reminder", new String[]{
                amount,
                "https://pay.razorpay.com/retry/" + eventId
        });
        return sendWithRateLimit(body, eventId, "PAYDAY_REMINDER");
    }

    private boolean sendWithRateLimit(String requestBody, UUID eventId, String actionType) {
        try {
            return RateLimiter.decorateSupplier(rateLimiter, () -> apiClient.sendMessage(requestBody, eventId, actionType)).get();
        } catch (io.github.resilience4j.ratelimiter.RequestNotPermitted e) {
            log.warn("[whatsapp] Rate limited — deferring {} for event {}", actionType, eventId);
            return false;
        }
    }

    private String buildTemplateMessage(String to, String templateName, String[] parameters) {
        StringBuilder params = new StringBuilder("[");
        for (int i = 0; i < parameters.length; i++) {
            if (i > 0) params.append(",");
            params.append(String.format("""
                    {"type":"text","text":"%s"}""", parameters[i]));
        }
        params.append("]");

        return String.format("""
                {
                  "messaging_product": "whatsapp",
                  "to": "%s",
                  "type": "template",
                  "template": {
                    "name": "%s",
                    "language": {"code": "en"},
                    "components": [
                      {
                        "type": "body",
                        "parameters": %s
                      }
                    ]
                  }
                }""", to, templateName, params);
    }
}
