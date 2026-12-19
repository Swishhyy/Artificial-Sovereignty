package com.swishhyy.artificialsovereignty.llm;

import java.io.IOException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/** Which provider failures are worth retrying, and how long to wait between attempts. */
public record RetryPolicy(int maxRetries, long baseBackoffMillis, long maxBackoffMillis) {
    private static final int MAX_DOUBLINGS = 20;

    /**
     * Exponential backoff with "equal jitter": half of the capped delay is fixed, the other half
     * scales with {@code jitter} in [0, 1), so simultaneous Kings do not retry in lockstep.
     */
    public long backoffMillis(int retry, double jitter) {
        long ceiling = Math.min(maxBackoffMillis, baseBackoffMillis << Math.min(Math.max(retry, 0), MAX_DOUBLINGS));
        long fixed = ceiling / 2;
        return fixed + (long) (Math.min(Math.max(jitter, 0), 1) * (ceiling - fixed));
    }

    /** Connection errors, timeouts, 408, 429 and 5xx are transient; auth errors and bad requests are not. */
    public static boolean isTransient(Throwable failure) {
        Throwable cause = unwrap(failure);
        if (cause instanceof ProviderHttpException http) {
            int status = http.statusCode();
            return status == 408 || status == 429 || status >= 500;
        }
        return cause instanceof IOException || cause instanceof TimeoutException;
    }

    public static Throwable unwrap(Throwable failure) {
        Throwable cause = failure;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException) && cause.getCause() != null)
            cause = cause.getCause();
        return cause;
    }

    /** A short credential-free label for health reports, e.g. "http_429" or "HttpTimeoutException". */
    public static String errorClass(Throwable failure) {
        Throwable cause = unwrap(failure);
        return cause instanceof ProviderHttpException http ? "http_" + http.statusCode() : cause.getClass().getSimpleName();
    }
}
