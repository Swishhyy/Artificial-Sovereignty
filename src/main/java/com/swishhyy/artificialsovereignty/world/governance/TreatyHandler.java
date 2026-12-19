package com.swishhyy.artificialsovereignty.world.governance;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.governance.TreatyBook;
import com.swishhyy.artificialsovereignty.governance.TreatyOrders;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.HashMap;
import java.util.Map;

/** Validates treaty orders on copies of every involved book, then applies them and delivers notices. */
public final class TreatyHandler implements DecisionHandler {
    /** Same inbox bound as ordinary diplomacy; notices beyond it are dropped but the records still change. */
    private static final int INBOX_LIMIT = 32;
    private static final int NOTICE_CHARACTERS = 400;
    private static final int REVIEW_DELAY_TICKS = 20;

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        TreatyOrders orders = TreatyOrders.parse(value);
        String self = context.kingId();
        long day = context.day();
        for (String recipient : orders.correspondents(self)) {
            KingdomState other = context.kingdoms().get(recipient);
            if (other != null && !Envoys.canCorrespond(context.server(), context.config(), context.kingdom(), other))
                throw new IllegalArgumentException("Messenger mode: your King must stand beside King " + recipient + " to exchange treaty correspondence");
        }
        Map<String, TreatyBook> drafts = new HashMap<>();
        orders.execute(self, day, id -> {
            if (!drafts.containsKey(id)) {
                TreatyBook book = book(context, id);
                drafts.put(id, book == null ? null : book.copy());
            }
            return drafts.get(id);
        });
        return () -> {
            for (TreatyOrders.Notice notice : orders.execute(self, day, id -> book(context, id))) {
                String text = notice.text().length() > NOTICE_CHARACTERS ? notice.text().substring(0, NOTICE_CHARACTERS) : notice.text();
                KingdomState target = context.kingdoms().get(notice.to());
                if (target != null && target.inbox.size() < INBOX_LIMIT) {
                    target.inbox.add(self + ": " + text);
                    target.nextReviewTick = Math.min(target.nextReviewTick, context.tick() + REVIEW_DELAY_TICKS);
                }
                context.events().append(notice.to(), "treaty", self + " sent " + text);
                context.events().append(self, "treaty", "Sent to " + notice.to() + ": " + text);
            }
        };
    }

    /** The treaty book of an enabled, standing kingdom; null for any other id. */
    private static TreatyBook book(DecisionContext context, String id) {
        KingdomState kingdom = context.kingdoms().get(id);
        boolean enabled = context.config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(id));
        return kingdom == null || kingdom.collapsed || !enabled ? null : kingdom.civic().treaties;
    }
}
