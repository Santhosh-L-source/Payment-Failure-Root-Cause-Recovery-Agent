package com.razorpay.recovery.dto;

import com.razorpay.recovery.enums.FailureBucket;
import com.razorpay.recovery.enums.RecommendedAction;

public record ClassificationResult(
        FailureBucket predictedBucket,
        double confidenceScore,
        String reasoningText,
        RecommendedAction recommendedAction
) {}
