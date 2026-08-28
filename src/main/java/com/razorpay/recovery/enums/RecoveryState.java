package com.razorpay.recovery.enums;

public enum RecoveryState {
    FAILED,
    PENDING_CLASSIFICATION,
    CLASSIFIED,
    ACTION_TAKEN,
    RETRY_PENDING,
    SUCCESS,
    MAX_ATTEMPTS_REACHED,
    MANUAL_REVIEW
}
