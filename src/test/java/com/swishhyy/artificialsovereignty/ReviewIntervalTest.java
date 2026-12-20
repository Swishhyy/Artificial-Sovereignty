package com.swishhyy.artificialsovereignty;

import com.swishhyy.artificialsovereignty.config.ModConfiguration.Limits;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReviewIntervalTest {
    @Test
    void minutesWinThenSlowOldDaysThenFiveMinuteDefault() {
        assertEquals(2 * 1200L, new Limits(128, 64, 3, 1, 8, 2).reviewIntervalTicks());
        assertEquals(3 * 24000L, new Limits(128, 64, 3, 3, 8).reviewIntervalTicks(), "an old file asking for 3 days keeps it");
        assertEquals(5 * 1200L, new Limits(128, 64, 3, 1, 8).reviewIntervalTicks(), "an old file on 1 day moves to 5 minutes");
    }
}
