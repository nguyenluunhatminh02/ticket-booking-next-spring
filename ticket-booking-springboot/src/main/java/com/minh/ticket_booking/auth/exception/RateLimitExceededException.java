package com.minh.ticket_booking.auth.exception;

import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends AuthException {
    private final long retryAfterSeconds;

    public RateLimitExceededException() {
        super("Too many requests. Please try again later.", HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED");
        this.retryAfterSeconds = 60;
    }

    public RateLimitExceededException(long retryAfterSeconds) {
        super(String.format("Too many requests. Please try again in %d seconds.", retryAfterSeconds), HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() { return retryAfterSeconds; }
}
