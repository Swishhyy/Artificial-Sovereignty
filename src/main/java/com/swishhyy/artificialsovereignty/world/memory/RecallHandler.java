package com.swishhyy.artificialsovereignty.world.memory;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.ArtificialSovereignty;
import com.swishhyy.artificialsovereignty.memory.EventJournal;
import com.swishhyy.artificialsovereignty.memory.Recall;
import com.swishhyy.artificialsovereignty.memory.RecallQuery;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Applies "recall": searches only this King's memory, detailed journal and daily summaries. The disk search runs
 * on a background thread; the answer is handed back to the server thread for the next review.
 */
public final class RecallHandler implements DecisionHandler {
    private static final int REVIEW_DELAY_TICKS = 200;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        RecallQuery query = RecallQuery.parse(value);
        KingdomState kingdom = context.kingdom();
        var server = context.server();
        EventJournal journal = new EventJournal(
            server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(EventJournal.DIRECTORY), context.kingId());
        return () -> {
            java.time.Instant floor = kingdom.eventMemory().historyFloor();
            CompletableFuture.supplyAsync(() -> {
                try {
                    return journal.search(query, floor);
                } catch (IOException exception) {
                    ArtificialSovereignty.LOGGER.warn("Cannot read King {} journal for recall", context.kingId(), exception);
                    return null;
                }
            }).thenAccept(found -> server.execute(() -> {
                String failure = found == null ? "journal unreadable; only memory was searched\n" : "";
                EventJournal.Tail journalMatches = found == null ? new EventJournal.Tail(List.of(), 0, false) : found;
                kingdom.eventMemory().setRecallNote(failure + Recall.answer(query, kingdom.eventMemory(), journalMatches));
                kingdom.nextReviewTick = Math.min(kingdom.nextReviewTick, server.getTickCount() + REVIEW_DELAY_TICKS);
            }));
        };
    }
}
