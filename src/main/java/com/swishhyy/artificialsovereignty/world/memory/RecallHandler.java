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

/** Applies "recall": searches only this King's memory and journal tail, delivered in the next review. */
public final class RecallHandler implements DecisionHandler {
    /** Journal bytes read per recall, from the end of the file. */
    private static final int MAX_JOURNAL_BYTES = 256 * 1024;
    private static final int REVIEW_DELAY_TICKS = 200;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        RecallQuery query = RecallQuery.parse(value);
        KingdomState kingdom = context.kingdom();
        EventJournal journal = new EventJournal(
            context.server().getWorldPath(LevelResource.ROOT).resolve("data").resolve(EventJournal.DIRECTORY), context.kingId());
        return () -> {
            EventJournal.Tail tail;
            String failure = "";
            try {
                tail = journal.tail(MAX_JOURNAL_BYTES);
            } catch (IOException exception) {
                ArtificialSovereignty.LOGGER.warn("Cannot read King {} journal for recall", context.kingId(), exception);
                tail = new EventJournal.Tail(List.of(), 0, false);
                failure = "journal unreadable; only memory was searched\n";
            }
            kingdom.eventMemory().setRecallNote(failure + Recall.answer(query, kingdom.eventMemory(), tail));
            kingdom.nextReviewTick = Math.min(kingdom.nextReviewTick, context.tick() + REVIEW_DELAY_TICKS);
        };
    }
}
