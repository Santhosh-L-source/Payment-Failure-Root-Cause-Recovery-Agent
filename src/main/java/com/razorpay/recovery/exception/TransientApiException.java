package com.razorpay.recovery.exception;

public class TransientApiException extends RuntimeException {

    private final int statusCode;

    public TransientApiException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public TransientApiException(String message, Throwable cause) {
        super(message, cause);
        this.statusCode = 0;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
