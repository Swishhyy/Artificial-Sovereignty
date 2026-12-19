package com.swishhyy.artificialsovereignty.llm;

import java.io.IOException;

/** A non-2xx provider response. The body is never kept: it may echo prompts or account details. */
public final class ProviderHttpException extends IOException {
    private final int statusCode;

    public ProviderHttpException(int statusCode) {
        super("Provider HTTP " + statusCode + " (response redacted)");
        this.statusCode = statusCode;
    }

    public int statusCode() { return statusCode; }
}
