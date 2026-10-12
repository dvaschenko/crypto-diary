package com.company.diary.vault;

import java.time.Duration;

public class VaultThrottledException extends RuntimeException {

    private final Duration retryAfter;

    public VaultThrottledException(final Duration retryAfter) {
        super("Too many attempts, retry after " + retryAfter);
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
