package com.swishhyy.artificialsovereignty.world.succession;

import java.util.Arrays;
import java.util.Locale;

/** How a successor is chosen from the kingdom's living citizens when a King dies under the succession death policy. */
public enum SuccessionMode {
    FIRST_AVAILABLE, DESIGNATED_HEIR, OFFICER, LONGEST_SERVING, RANDOM, ELECTION, CONTEST, DYNASTY;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static SuccessionMode parse(String id) {
        return Arrays.stream(values()).filter(mode -> mode.id().equals(id)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("succession mode must be one of "
                + Arrays.stream(values()).map(SuccessionMode::id).toList()));
    }
}
