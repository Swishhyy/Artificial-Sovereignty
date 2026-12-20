package com.swishhyy.artificialsovereignty.notify;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class DiscordFeedTest {
    @Test void onlyDiscordWebhookUrlsAreAccepted() {
        new DiscordSettings("", List.of()).validate();
        new DiscordSettings("https://discord.com/api/webhooks/123456/abc_DEF-9", List.of()).validate();
        new DiscordSettings("https://canary.discord.com/api/webhooks/1/x", null).validate();
        for (String bad : List.of("http://discord.com/api/webhooks/1/x", "https://evil.example/api/webhooks/1/x",
                "https://discord.com.evil.example/api/webhooks/1/x", "https://discord.com/api/webhooks/1/x?wait=true&redirect=x",
                "https://discord.com/api/users/1"))
            assertThrows(IllegalArgumentException.class, () -> new DiscordSettings(bad, List.of()).validate(), bad);
        assertFalse(DiscordSettings.defaults().enabled());
    }

    @Test void importantEventsArePostedAndRoutineOnesAreNot() {
        var on = new DiscordSettings("https://discord.com/api/webhooks/1/x", List.of("recruitment"));
        assertTrue(DiscordFeed.posts(on, "king_death"));
        assertTrue(DiscordFeed.posts(on, "decision_rejected"));
        assertTrue(DiscordFeed.posts(on, "llm_error"), "provider errors are wanted even though routine");
        assertTrue(DiscordFeed.posts(on, "king_message"));
        assertFalse(DiscordFeed.posts(on, "observation"));
        assertFalse(DiscordFeed.posts(on, "recruitment"), "muted");
        assertFalse(DiscordFeed.posts(DiscordSettings.defaults(), "king_death"), "no URL, no posts");
    }

    @Test void untrustedTextCannotPingOrBreakFormattingAndMessagesFitDiscord() {
        String line = DiscordFeed.line("Realm", 3, "king_message", "@everyone **free** `x`\nnext");
        assertFalse(line.contains("@everyone"), line);
        assertTrue(line.contains("\\*\\*free\\*\\*") && !line.contains("\n"), line);
        var lines = new java.util.ArrayDeque<String>();
        for (int i = 0; i < 50; i++) lines.add("x".repeat(300));
        String first = DiscordFeed.nextMessage(lines);
        assertTrue(first.length() <= 1900, "under Discord's 2000-character limit");
        assertEquals(50 - first.split("\n").length, lines.size(), "the rest waits for the next message");
        assertEquals(2_500, DiscordFeed.retryAfterMillis("{\"retry_after\": 2.5}"));
        assertEquals(5_000, DiscordFeed.retryAfterMillis("not json"));
    }
}
