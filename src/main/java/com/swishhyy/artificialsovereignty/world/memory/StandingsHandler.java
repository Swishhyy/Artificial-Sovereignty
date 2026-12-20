package com.swishhyy.artificialsovereignty.world.memory;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.memory.Standings;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import java.util.ArrayList;
import java.util.List;

/**
 * Applies "standings". Players must be ones this kingdom has observed (by name or player:UUID) and kingdoms must
 * exist, so the record only ever holds parties the King legitimately knows. Every entry is checked before any applies.
 */
public final class StandingsHandler implements DecisionHandler {
    private record Resolved(String key, String name, Standings.Change change) {}

    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        List<Resolved> resolved = new ArrayList<>();
        for (Standings.Change change : Standings.parse(value)) {
            String subject = change.subject();
            if (subject.startsWith("kingdom:")) {
                String id = subject.substring("kingdom:".length());
                if (!context.kingdoms().containsKey(id) || id.equals(context.kingId()))
                    throw new IllegalArgumentException("standings: no other kingdom " + id);
                resolved.add(new Resolved("kingdom:" + id, id, change));
                continue;
            }
            String uuid = context.kingdom().civic().resolvePlayer(subject);
            if (uuid == null) throw new IllegalArgumentException("standings: your kingdom has never observed a player called " + subject);
            var record = context.kingdom().civic().reputation.get(uuid);
            resolved.add(new Resolved("player:" + uuid, record == null || record.name.isEmpty() ? subject : record.name, change));
        }
        Standings standings = context.kingdom().standings();
        long day = context.day();
        // Validate capacity up front so a full record rejects the whole field, not half of it.
        long added = resolved.stream().filter(r -> standings.get(r.key()) == null && !Standings.FORGET.equals(r.change().status())).count();
        long removed = resolved.stream().filter(r -> standings.get(r.key()) != null && Standings.FORGET.equals(r.change().status())).count();
        if (standings.size() + added - removed > Standings.MAX_ENTRIES)
            throw new IllegalArgumentException("standings are full (" + Standings.MAX_ENTRIES + "); forget some first");
        return () -> {
            for (Resolved entry : resolved) {
                if (Standings.FORGET.equals(entry.change().status())) standings.apply(entry.key(), entry.name(), entry.change(), day);
            }
            for (Resolved entry : resolved) {
                if (!Standings.FORGET.equals(entry.change().status())) standings.apply(entry.key(), entry.name(), entry.change(), day);
            }
        };
    }
}
