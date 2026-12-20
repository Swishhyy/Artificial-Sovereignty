package com.swishhyy.artificialsovereignty.notify;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.memory.EventImportance;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Posts important kingdom events, player conversations and errors to the administrator's Discord webhook. Callers only
 * queue a line (never blocking the server thread); one background thread batches lines into a message every few
 * seconds, respecting Discord's rate limits. The queue is bounded: when Discord is unreachable, the oldest lines are
 * dropped and counted, never piled up.
 */
public final class DiscordFeed {
    static final int MAX_QUEUED = 300;
    static final int MAX_MESSAGE = 1900; // Discord's content limit is 2000 characters
    static final int MAX_LINE = 400;
    private static final long SEND_EVERY_SECONDS = 3;
    /** Routine categories that are still worth seeing: the King's own words, its objectives and provider errors. */
    private static final Set<String> ALSO_POSTED = Set.of("king_message", "decision", "llm_error");

    // shortcut: one process-wide feed, like the other subsystem settings; a server runs one world at a time.
    private static volatile DiscordSettings settings = DiscordSettings.defaults();
    private static final Deque<String> queue = new ArrayDeque<>();
    private static int dropped;
    private static long pausedUntilMillis;
    private static int failures;
    private static ScheduledExecutorService sender;
    private static HttpClient http;

    private DiscordFeed() {}

    public static synchronized void activate(DiscordSettings next) {
        next.validate();
        settings = next;
        if (next.enabled() && sender == null) {
            http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
            sender = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "artificial-sovereignty-discord");
                thread.setDaemon(true);
                return thread;
            });
            sender.scheduleWithFixedDelay(DiscordFeed::sendSafely, SEND_EVERY_SECONDS, SEND_EVERY_SECONDS, TimeUnit.SECONDS);
        }
        if (!next.enabled()) synchronized (queue) {
            queue.clear();
        }
    }

    /** Whether events of {@code category} are posted: notable and critical ones, plus a few routine ones worth seeing. */
    static boolean posts(DiscordSettings settings, String category) {
        if (!settings.enabled() || settings.mutedCategories().contains(category)) return false;
        return ALSO_POSTED.contains(category) || EventImportance.of(category) != EventImportance.ROUTINE;
    }

    /** A kingdom event, from the event pipe. Server thread; returns at once. */
    public static void event(String kingdom, long day, String category, String summary) {
        DiscordSettings current = settings;
        if (posts(current, category)) queue(line(kingdom, day, category, summary));
    }

    /** A player speaking to a King. Server thread; returns at once. */
    public static void playerSpoke(String player, String kingdom, long day, String text) {
        if (settings.enabled() && !settings.mutedCategories().contains("player_speech"))
            queue(line(kingdom, day, "player_speech", player + ": " + text));
    }

    static String line(String kingdom, long day, String category, String summary) {
        String text = "**" + plain(kingdom) + "** · day " + day + " · `" + category + "` " + plain(summary);
        return text.length() > MAX_LINE ? text.substring(0, MAX_LINE - 1) + "…" : text;
    }

    /** Untrusted text (model output, player chat) loses Markdown that could break the message or fake formatting. */
    static String plain(String text) {
        if (text == null) return "";
        return text.replaceAll("[\\r\\n]+", " ").replaceAll("([*_`~|>\\\\])", "\\\\$1").replace("@", "@\u200b");
    }

    private static void queue(String line) {
        synchronized (queue) {
            if (queue.size() >= MAX_QUEUED) {
                queue.pollFirst();
                dropped++;
            }
            queue.addLast(line);
        }
    }

    /** Takes lines for one message, oldest first, within Discord's size limit. */
    static String nextMessage(Deque<String> lines) {
        StringBuilder message = new StringBuilder();
        while (!lines.isEmpty() && message.length() + lines.peekFirst().length() + 1 <= MAX_MESSAGE)
            message.append(lines.pollFirst()).append('\n');
        return message.toString().strip();
    }

    private static void sendSafely() {
        try {
            send();
        } catch (RuntimeException unexpected) {
            ArtificialSovereignty.LOGGER.warn("Discord feed: {}", unexpected.toString());
        }
    }

    private static void send() {
        DiscordSettings current = settings;
        if (!current.enabled() || System.currentTimeMillis() < pausedUntilMillis) return;
        String message;
        synchronized (queue) {
            if (dropped > 0) {
                queue.addFirst("*(" + dropped + " earlier lines dropped while Discord was unreachable)*");
                dropped = 0;
            }
            message = nextMessage(queue);
        }
        if (message.isEmpty()) return;
        JsonObject body = new JsonObject();
        body.addProperty("username", "Artificial Sovereignty");
        body.addProperty("content", message);
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new JsonArray()); // never ping anyone, whatever a King or player wrote
        body.add("allowed_mentions", mentions);
        HttpRequest request = HttpRequest.newBuilder(URI.create(current.webhookUrl()))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 429) {
                requeue(message);
                pausedUntilMillis = System.currentTimeMillis() + retryAfterMillis(response.body());
            } else if (status >= 400) {
                failed("Discord answered HTTP " + status + " (check webhookUrl in discord.json)");
            } else {
                failures = 0;
            }
        } catch (java.io.IOException unreachable) {
            requeue(message);
            failed("Discord is unreachable: " + unreachable.getClass().getSimpleName());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static void requeue(String message) {
        synchronized (queue) {
            String[] lines = message.split("\n");
            for (int index = lines.length - 1; index >= 0; index--) queue.addFirst(lines[index]);
            while (queue.size() > MAX_QUEUED) {
                queue.pollLast();
                dropped++;
            }
        }
    }

    /** Backs off up to a minute after repeated failures; logs without the URL, which holds the webhook's secret token. */
    private static void failed(String reason) {
        failures++;
        pausedUntilMillis = System.currentTimeMillis() + Math.min(60_000L, 3_000L * failures);
        if (failures == 1 || failures % 20 == 0) ArtificialSovereignty.LOGGER.warn("Discord feed: {} ({} failures in a row)", reason, failures);
    }

    static long retryAfterMillis(String body) {
        try {
            double seconds = JsonParser.parseString(body).getAsJsonObject().get("retry_after").getAsDouble();
            return Math.max(1_000L, Math.min(60_000L, (long) (seconds * 1000)));
        } catch (RuntimeException unreadable) {
            return 5_000L;
        }
    }
}
