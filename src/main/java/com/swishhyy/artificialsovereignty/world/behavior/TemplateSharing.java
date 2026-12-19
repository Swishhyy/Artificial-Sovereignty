package com.swishhyy.artificialsovereignty.world.behavior;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.behavior.BehaviorMachine;
import com.swishhyy.artificialsovereignty.behavior.WorkReport;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.governance.Envoys;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The copy, share, adopt and compare operations of the "templates" decision field. Prepare methods never mutate. */
public final class TemplateSharing {
    private static final int INBOX_LIMIT = 32;
    private static final int REVIEW_DELAY_TICKS = 20;
    private static final int MAX_NOTES = 5000;
    private static final long COMPARE_REVIEW_DELAY = 200;

    private TemplateSharing() {}

    /** Each new id as a checked duplicate of its source. */
    public static List<BehaviorMachine> copies(KingdomState kingdom, JsonObject copy) {
        List<BehaviorMachine> copies = new ArrayList<>();
        for (var entry : copy.entrySet()) {
            BehaviorMachine source = kingdom.templates.get(entry.getValue().getAsString());
            if (source == null)
                throw new IllegalArgumentException("templates.copy: source '" + entry.getValue().getAsString() + "' does not exist; known: " + kingdom.templates.keySet());
            requireNew(kingdom, entry.getKey(), "templates.copy");
            copies.add(TemplateComposition.verify(kingdom, source.withId(entry.getKey())));
        }
        return copies;
    }

    /** Offered template key to the checked graph it will be published as. */
    public static Map<String, BehaviorMachine> adoptions(KingdomState kingdom, JsonObject adopt) {
        Map<String, BehaviorMachine> adopted = new LinkedHashMap<>();
        var offers = kingdom.management == null || kingdom.management.sharedTemplates == null ? Map.<String, BehaviorMachine>of()
            : kingdom.management.sharedTemplates;
        for (var entry : adopt.entrySet()) {
            BehaviorMachine offered = offers.get(entry.getKey());
            if (offered == null)
                throw new IllegalArgumentException("templates.adopt: no template offered as '" + entry.getKey() + "'; offered: " + offers.keySet());
            String local = entry.getValue().getAsString();
            requireNew(kingdom, local, "templates.adopt");
            adopted.put(entry.getKey(), TemplateComposition.verify(kingdom, offered.withId(local)));
        }
        return adopted;
    }

    /** Checks the recipient and the designs now; the returned applier delivers them as an offer and a letter. */
    public static Runnable share(DecisionContext context, JsonObject share) {
        String recipient = share.get("king").getAsString();
        KingdomState other = context.kingdoms().get(recipient);
        boolean enabled = context.config().kings().stream().anyMatch(king -> king.enabled() && king.id().equals(recipient));
        if (other == null || other.collapsed || !enabled || recipient.equals(context.kingId()))
            throw new IllegalArgumentException("templates.share: '" + recipient + "' is not another standing kingdom; known: " + context.kingdoms().keySet());
        if (!Envoys.canCorrespond(context.server(), context.config(), context.kingdom(), other))
            throw new IllegalArgumentException("templates.share: messenger mode needs your King beside King " + recipient + " to hand over designs");
        Map<String, BehaviorMachine> designs = new LinkedHashMap<>();
        for (JsonElement id : share.getAsJsonArray("templates")) {
            BehaviorMachine machine = context.kingdom().templates.get(id.getAsString());
            if (machine == null)
                throw new IllegalArgumentException("templates.share: unknown template " + id.getAsString() + "; known: " + context.kingdom().templates.keySet());
            designs.put(context.kingId() + ":" + machine.id(), machine);
        }
        return () -> {
            designs.forEach((key, machine) -> other.management().offerTemplate(key, machine));
            if (other.inbox.size() < INBOX_LIMIT) {
                other.inbox.add(context.kingId() + ": shared behavior templates " + designs.keySet()
                    + "; adopt with {\"templates\":{\"adopt\":{\"<key>\":\"<new local id>\"}}} or ignore them");
                other.nextReviewTick = Math.min(other.nextReviewTick, context.tick() + REVIEW_DELAY_TICKS);
            }
            context.events().append(context.kingId(), "template", "Shared " + designs.keySet() + " with " + recipient);
            context.events().append(recipient, "template", context.kingId() + " offered templates " + designs.keySet());
        };
    }

    /** Writes each named template's (or kept version's) totals into the King's knowledge notes. */
    public static void compare(KingdomState kingdom, List<String> names, boolean appendToNotes, long tick) {
        StringBuilder text = new StringBuilder("compare:");
        for (String name : names) text.append("\n").append(name).append(": ").append(totals(kingdom, name));
        String notes = appendToNotes ? kingdom.knowledgeNotes + "\n" + text : text.toString();
        kingdom.knowledgeNotes = notes.length() > MAX_NOTES ? notes.substring(0, MAX_NOTES) : notes;
        kingdom.nextReviewTick = Math.min(kingdom.nextReviewTick, tick + COMPARE_REVIEW_DELAY);
    }

    private static String totals(KingdomState kingdom, String name) {
        int at = name.indexOf('@');
        String id = at < 0 ? name : name.substring(0, at);
        if (at < 0) {
            WorkReport report = kingdom.reports.get(id);
            if (!kingdom.templates.containsKey(id)) return "no such template";
            return report == null ? "no work recorded yet" : report.summary();
        }
        int version = Integer.parseInt(name.substring(at + 1));
        WorkReport live = kingdom.reports.get(id);
        if (live != null && live.revision() == version) return live.totals() + " (live)";
        String kept = kingdom.templateHistory().summary(id, version);
        return kept != null ? kept : "no recorded totals for that version (never ran, not kept, or from an older save)";
    }

    private static void requireNew(KingdomState kingdom, String id, String where) {
        if (kingdom.templates.containsKey(id))
            throw new IllegalArgumentException(where + ": template '" + id + "' already exists; choose a new id or retire it first");
    }
}
