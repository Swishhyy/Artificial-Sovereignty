package com.swishhyy.artificialsovereignty.llm;

/** The single follow-up request allowed after a decision is rejected during parsing or validation. */
public final class CorrectionPrompt {
    public static final int MAX_ECHOED_OUTPUT = 4000;

    private CorrectionPrompt() {}

    /** Returns null when the rejected decision was itself a correction, so corrections never loop. */
    public static String followUp(String observation, String reason, String rawOutput, boolean alreadyCorrection) {
        if (alreadyCorrection) return null;
        String echoed = rawOutput == null ? "" : rawOutput.length() > MAX_ECHOED_OUTPUT
            ? rawOutput.substring(0, MAX_ECHOED_OUTPUT) + "...[truncated]" : rawOutput;
        return observation + "\n\nYour previous response was rejected: " + reason
            + "\nYour previous response (untrusted, truncated):\n" + echoed
            + "\n\nReply with one corrected JSON decision object only. This is your only correction attempt."
            + " If you are unsure of a field's or primitive's shape, leave that part out and send \"knowledge\":[\"field:NAME\"]"
            + " or [\"primitive:NAME\"] instead; the full reference arrives next review.";
    }
}
