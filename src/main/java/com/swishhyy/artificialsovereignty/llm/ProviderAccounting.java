package com.swishhyy.artificialsovereignty.llm;

import com.swishhyy.artificialsovereignty.config.ModConfiguration;

/** Records the cost and diagnostics of finished strategic exchanges in a King's {@link ProviderUsage}. */
public final class ProviderAccounting {
    public static final String ACCEPTED = "accepted", REJECTED = "rejected", FAILED = "failed";

    private ProviderAccounting() {}

    /**
     * Charges the administrator-priced cost (provider-reported tokens, else a character estimate split into
     * prompt and response) and logs the exchange. Returns the cost charged.
     */
    public static double answered(ProviderUsage usage, ProviderSettings settings, long today, ProviderGateway.Outcome outcome,
                                  long latencyMillis, long promptCharacters, String rejection, boolean correction, long nowMillis) {
        InferenceClient.Result result = outcome.result();
        boolean reported = result.inputTokens() >= 0 && result.outputTokens() >= 0;
        long input = reported ? result.inputTokens() : ProviderUsage.estimateTokens(promptCharacters);
        long output = reported ? result.outputTokens() : ProviderUsage.estimateTokens(result.text().length());
        double cost = settings.cost(outcome.target().model(), input, output);
        usage.recordCost(today, cost);
        usage.log(new RequestRecord(nowMillis, outcome.usedFallback() ? "fallback" : "primary", outcome.target().provider(),
            outcome.target().model(), latencyMillis, reported ? input : -1, reported ? output : -1, cost,
            rejection == null ? ACCEPTED : REJECTED, rejection, correction, outcome.omittedCharacters()));
        return cost;
    }

    public static void failed(ProviderUsage usage, long today, ModConfiguration.King target, boolean fallback,
                              long latencyMillis, Throwable failure, boolean correction, long nowMillis) {
        usage.recordFailure(today);
        usage.log(new RequestRecord(nowMillis, fallback ? "fallback" : "primary", target.provider(), target.model(), latencyMillis,
            -1, -1, 0, FAILED, RetryPolicy.errorClass(failure), correction, 0));
    }
}
