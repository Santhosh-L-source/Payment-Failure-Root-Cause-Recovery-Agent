package com.razorpay.recovery.service;

import com.razorpay.recovery.config.RecoveryProperties;
import com.razorpay.recovery.dto.ClassificationResult;
import com.razorpay.recovery.entity.OutcomeTracking;
import com.razorpay.recovery.entity.PaymentFailureEvent;
import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.enums.*;
import com.razorpay.recovery.repository.OutcomeTrackingRepository;
import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.repository.RecoveryActionLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class RecoveryStateMachine {

    private static final Logger log = LoggerFactory.getLogger(RecoveryStateMachine.class);

    private final ClassificationService classificationService;
    private final WhatsAppService whatsAppService;
    private final PaymentFailureEventRepository eventRepository;
    private final RecoveryActionLogRepository actionLogRepository;
    private final OutcomeTrackingRepository outcomeRepository;
    private final RecoveryProperties properties;

    public RecoveryStateMachine(
            ClassificationService classificationService,
            WhatsAppService whatsAppService,
            PaymentFailureEventRepository eventRepository,
            RecoveryActionLogRepository actionLogRepository,
            OutcomeTrackingRepository outcomeRepository,
            RecoveryProperties properties) {
        this.classificationService = classificationService;
        this.whatsAppService = whatsAppService;
        this.eventRepository = eventRepository;
        this.actionLogRepository = actionLogRepository;
        this.outcomeRepository = outcomeRepository;
        this.properties = properties;
    }

    @Transactional
    public RecoveryActionLog processEvent(PaymentFailureEvent event) {
        MDC.put("eventId", event.getEventId().toString());
        try {
            log.info("[state-machine] Processing event — current state: {}", event.getRecoveryState());

            ClassificationResult result = classificationService.classify(event);
            log.info("[state-machine] Classification: bucket={}, confidence={}, action={}",
                    result.predictedBucket(), result.confidenceScore(), result.recommendedAction());

            event.setRecoveryState(RecoveryState.CLASSIFIED);
            eventRepository.save(event);

            RecoveryActionLog actionLog = createActionLog(event, result);

            if (result.predictedBucket() == FailureBucket.FRAUD_RISK) {
                handleFraudRisk(event, actionLog);
                return actionLog;
            }

            if (result.confidenceScore() < properties.getConfidenceThreshold()) {
                handleLowConfidence(event, actionLog);
                return actionLog;
            }

            executeRecoveryAction(event, result, actionLog);
            return actionLog;
        } finally {
            MDC.remove("eventId");
        }
    }

    @Async("classificationExecutor")
    @Transactional
    public void processEventAsync(UUID eventId) {
        PaymentFailureEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("Event not found: " + eventId));
        processEvent(event);
    }

    @Transactional
    public void recordOutcome(UUID eventId, boolean success, int attempts) {
        MDC.put("eventId", eventId.toString());
        try {
            PaymentFailureEvent event = eventRepository.findById(eventId)
                    .orElseThrow(() -> new IllegalArgumentException("Event not found: " + eventId));

            OutcomeTracking outcome = OutcomeTracking.builder()
                    .eventId(eventId)
                    .retrySuccess(success)
                    .retryTimestamp(LocalDateTime.now())
                    .attemptsBeforeSuccess(attempts)
                    .stoppedReason(success ? StoppedReason.PAID : StoppedReason.MAX_ATTEMPTS)
                    .build();

            outcomeRepository.save(outcome);

            if (success) {
                event.setRecoveryState(RecoveryState.SUCCESS);
            } else {
                event.setRecoveryState(RecoveryState.MAX_ATTEMPTS_REACHED);
            }
            eventRepository.save(event);

            log.info("[state-machine] Outcome recorded: success={}", success);
        } finally {
            MDC.remove("eventId");
        }
    }

    private RecoveryActionLog createActionLog(PaymentFailureEvent event, ClassificationResult result) {
        RecoveryActionLog actionLog = RecoveryActionLog.builder()
                .eventId(event.getEventId())
                .predictedBucket(result.predictedBucket())
                .confidenceScore(result.confidenceScore())
                .actionTaken(result.recommendedAction().name())
                .actionTimestamp(LocalDateTime.now())
                .channel(mapActionToChannel(result.recommendedAction()))
                .reasoningText(result.reasoningText())
                .build();

        return actionLogRepository.save(actionLog);
    }

    private void handleFraudRisk(PaymentFailureEvent event, RecoveryActionLog actionLog) {
        log.warn("[state-machine] FRAUD_RISK detected — routing to manual review");
        event.setRecoveryState(RecoveryState.MANUAL_REVIEW);
        actionLog.setActionTaken("MANUAL_REVIEW_NO_ACTION");
        actionLog.setChannel(Channel.NONE);
        eventRepository.save(event);
        actionLogRepository.save(actionLog);
    }

    private void handleLowConfidence(PaymentFailureEvent event, RecoveryActionLog actionLog) {
        log.info("[state-machine] Low confidence ({}) — routing to manual review", actionLog.getConfidenceScore());
        event.setRecoveryState(RecoveryState.MANUAL_REVIEW);
        actionLog.setActionTaken("MANUAL_REVIEW_NO_ACTION");
        actionLog.setChannel(Channel.NONE);
        eventRepository.save(event);
        actionLogRepository.save(actionLog);
    }

    private void executeRecoveryAction(PaymentFailureEvent event, ClassificationResult result, RecoveryActionLog actionLog) {
        if (event.getNudgeCount() >= properties.getMaxNudges()) {
            log.info("[state-machine] Max nudges ({}) reached — stopping", properties.getMaxNudges());
            event.setRecoveryState(RecoveryState.MAX_ATTEMPTS_REACHED);
            eventRepository.save(event);
            return;
        }

        RecommendedAction validatedAction = validateActionForBucket(result.predictedBucket(), result.recommendedAction());
        if (validatedAction != result.recommendedAction()) {
            log.warn("[state-machine] Action override: LLM suggested {} for bucket {}, corrected to {}",
                    result.recommendedAction(), result.predictedBucket(), validatedAction);
            actionLog.setActionTaken(validatedAction.name());
            actionLogRepository.save(actionLog);
        }

        String customerPhone = "91" + event.getCustomerId();

        switch (validatedAction) {
            case WHATSAPP_ALTERNATE_METHOD -> {
                whatsAppService.sendAlternateMethodNudge(customerPhone, event.getEventId(), event.getAmount().toString());
                event.setNudgeCount(event.getNudgeCount() + 1);
                event.setRecoveryState(RecoveryState.ACTION_TAKEN);
            }
            case WHATSAPP_RETRY_NUDGE -> {
                whatsAppService.sendRetryNudge(customerPhone, event.getEventId());
                event.setNudgeCount(event.getNudgeCount() + 1);
                event.setRecoveryState(RecoveryState.ACTION_TAKEN);
            }
            case SILENT_AUTO_RETRY -> {
                log.info("[state-machine] Silent auto-retry queued");
                event.setRecoveryState(RecoveryState.RETRY_PENDING);
            }
            case SCHEDULE_PAYDAY_REMINDER -> {
                whatsAppService.sendPaydayReminder(customerPhone, event.getEventId(), event.getAmount().toString());
                event.setNudgeCount(event.getNudgeCount() + 1);
                event.setRecoveryState(RecoveryState.ACTION_TAKEN);
            }
            case MANUAL_REVIEW_NO_ACTION -> {
                event.setRecoveryState(RecoveryState.MANUAL_REVIEW);
            }
        }

        eventRepository.save(event);
        log.info("[state-machine] Recovery action executed: {} → state={}", validatedAction, event.getRecoveryState());
    }

    private RecommendedAction validateActionForBucket(FailureBucket bucket, RecommendedAction llmAction) {
        return switch (bucket) {
            case BANK_DECLINE -> (llmAction == RecommendedAction.WHATSAPP_ALTERNATE_METHOD
                    || llmAction == RecommendedAction.MANUAL_REVIEW_NO_ACTION)
                    ? llmAction : RecommendedAction.WHATSAPP_ALTERNATE_METHOD;
            case USER_ERROR -> (llmAction == RecommendedAction.WHATSAPP_RETRY_NUDGE
                    || llmAction == RecommendedAction.MANUAL_REVIEW_NO_ACTION)
                    ? llmAction : RecommendedAction.WHATSAPP_RETRY_NUDGE;
            case TECHNICAL_FAILURE -> (llmAction == RecommendedAction.SILENT_AUTO_RETRY
                    || llmAction == RecommendedAction.MANUAL_REVIEW_NO_ACTION)
                    ? llmAction : RecommendedAction.SILENT_AUTO_RETRY;
            case INSUFFICIENT_FUNDS -> (llmAction == RecommendedAction.SCHEDULE_PAYDAY_REMINDER
                    || llmAction == RecommendedAction.MANUAL_REVIEW_NO_ACTION)
                    ? llmAction : RecommendedAction.SCHEDULE_PAYDAY_REMINDER;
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
}
