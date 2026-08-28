package com.razorpay.recovery.dto;

public record RetryOutcomeRequest(
        boolean success,
        int attemptsBeforeSuccess
) {}
