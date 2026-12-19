package com.swishhyy.artificialsovereignty.world.governance;

import com.swishhyy.artificialsovereignty.governance.GovernanceSettings;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.governance.Justice;
import com.swishhyy.artificialsovereignty.governance.Polity;
import com.swishhyy.artificialsovereignty.navigation.GeographyMemory;
import com.swishhyy.artificialsovereignty.navigation.Place;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.List;
import java.util.function.Supplier;

/**
 * Applies the King's structured laws to one observed player event: jurisdiction, exceptions, warnings,
 * escalation and every response. Responses are records, demands and messages; only "hostile" changes a
 * stance, and only when the server allows player hostility. Nothing here moves items except a forced
 * fine the administrator enabled.
 */
public final class LawEnforcement {
    /** A server that allows forced fines still needs the King close enough to collect them. */
    private static final double FORCED_FINE_DISTANCE_SQR = 256;
    private static final int REVIEW_DELAY_TICKS = 40;
    private final CivicWorld world;
    private final Supplier<GovernanceSettings> settings;
    private final Payments payments;

    LawEnforcement(CivicWorld world, Supplier<GovernanceSettings> settings, Payments payments) {
        this.world = world;
        this.settings = settings;
        this.payments = payments;
    }

    /** Every law enforcing {@code event}; {@code where} is the event's position, or null for the player's own. */
    public void enforce(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String event, BlockPos where) {
        if (!settings.get().eventEnabled(event)) return;
        for (var entry : List.copyOf(state.government.enforcement.entrySet()))
            if (entry.getValue().event().equals(event)) enforceRule(server, id, state, player, entry.getKey(), entry.getValue(), where);
    }

    /** One rule whose event already happened, e.g. a held condition the territory watch saw start. */
    void enforceRule(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String lawId,
                     Government.Enforcement rule, BlockPos where) {
        String law = state.government.laws.get(lawId);
        if (law == null || !settings.get().eventEnabled(rule.event()) || exempt(state, player, rule)
            || !inJurisdiction(state, rule, player, where == null ? player.blockPosition() : where)) return;
        String uuid = player.getUUID().toString();
        String name = player.getName().getString();
        long day = CivicWorld.day(server);
        Justice justice = state.civic().justice;
        var existing = justice.get(uuid);
        int prior = existing == null ? 0 : existing.lawCounts.getOrDefault(lawId, 0);
        List<String> responses = rule.responsesFor(prior).stream().filter(settings.get()::responseEnabled).toList();
        justice.record(uuid, name, new Justice.Offense(day, lawId, rule.event(), rule.effectiveSeverity(), String.join("+", responses)));
        Payments.note(server, state, player, "law_violation", lawId);
        if (responses.stream().anyMatch(response -> !response.equals("report")))
            player.sendSystemMessage(Component.literal("[" + id + "] Law" + (rule.authority() == null ? "" : " (enforced by the "
                + rule.authority() + ")") + ": " + law + (responses.equals(List.of("warn")) && rule.warnings() > 0
                ? " (warning " + (prior + 1) + " of " + rule.warnings() + ")" : "")));
        for (String response : responses) respond(server, id, state, player, lawId, rule, response, day);
        state.nextReviewTick = Math.min(state.nextReviewTick, server.getTickCount() + REVIEW_DELAY_TICKS);
        world.event(server, id, "law_event", name + " triggered " + lawId + " (" + rule.event() + ": " + String.join("+", responses) + ")");
    }

    boolean exempt(KingdomState state, ServerPlayer player, Government.Enforcement rule) {
        String name = player.getName().getString();
        String uuid = player.getUUID().toString();
        return rule.exempts(state.members.get(name), state.government.playerStance(name, uuid),
            !state.civic().appointments.officesOf(uuid).isEmpty());
    }

    /** Laws without a zone cover the whole claim; zoned laws cover their named place's radius only. */
    static boolean inJurisdiction(KingdomState state, Government.Enforcement rule, ServerPlayer player, BlockPos where) {
        if (rule.zone() == null) return true;
        Place place = GeographyMemory.of(state).places().get(rule.zone());
        if (place == null) return false;
        int radius = rule.effectiveZoneRadius();
        return place.dimension().equals(player.level().dimension().identifier().toString())
            && Math.abs(where.getX() - place.x()) <= radius && Math.abs(where.getZ() - place.z()) <= radius
            && Math.abs(where.getY() - place.y()) <= radius;
    }

    private void respond(MinecraftServer server, String id, KingdomState state, ServerPlayer player, String lawId,
                         Government.Enforcement rule, String response, long day) {
        String uuid = player.getUUID().toString();
        Justice justice = state.civic().justice;
        switch (response) {
            case "hostile" -> {
                if (!world.config().rules().allowPlayerHostility()) return;
                // A UUID entry, once the King has set one, decides the stance; otherwise use the name, as the King does,
                // so a later peace "player:Name" from the King is not shadowed by an entry it never wrote.
                String byUuid = "player:" + uuid;
                String subject = state.government.relationships.containsKey(byUuid) ? byUuid : "player:" + player.getName().getString();
                if (state.government.relationships.containsKey(subject) || state.government.relationships.size() < Government.MAX_RELATIONSHIPS)
                    state.government.setRelationship(subject, "hostile");
            }
            case "wanted" -> {
                justice.declareWanted(uuid, day + rule.wantedDays());
                tell(player, id, "You are wanted until day " + justice.get(uuid).wantedUntilDay + ".");
            }
            case "fine" -> {
                justice.demandFine(uuid, rule.fineBread(), day);
                if (settings.get().allowForcedFines() && payments.collectFine(server, id, state, player, FORCED_FINE_DISTANCE_SQR, "collected")) return;
                tell(player, id, "Fine: " + rule.fineBread() + " bread for " + lawId + " (owed in total: " + justice.fineOwed(uuid)
                    + "). Pay with \"@" + id + " pay fine\" near the King.");
            }
            case "restitution" -> {
                String item = rule.restitutionItem().contains(":") ? rule.restitutionItem() : "minecraft:" + rule.restitutionItem();
                justice.demandRestitution(uuid, item, rule.restitutionCount());
                tell(player, id, "Restitution owed: " + rule.restitutionCount() + " " + item + ". Pay with \"@" + id
                    + " pay restitution\" near the King.");
            }
            case "exile" -> {
                justice.exile(uuid, day + rule.exileDays());
                Payments.note(server, state, player, "exiled", "until day " + (day + rule.exileDays()));
                tell(player, id, "You are exiled until day " + (day + rule.exileDays()) + "; entering the territory is an offense.");
            }
            case "detain" -> detain(server, id, state, player, day + rule.detainDays());
            case "trial" -> {
                state.civic().trials.open(uuid, player.getName().getString(), day, lawId + " (" + rule.event() + ")");
                tell(player, id, "You will stand trial before the King for " + lawId + ".");
            }
            default -> { } // warn and report need nothing beyond the record and the law message.
        }
    }

    /** Starts a detention sentence for a player, unless the server keeps players out of detention. */
    void detain(MinecraftServer server, String id, KingdomState state, ServerPlayer player, long untilDay) {
        if (settings.get().playerDetention().equals("off")) return;
        String uuid = player.getUUID().toString();
        state.civic().justice.detain(uuid, untilDay);
        Payments.note(server, state, player, "detained", "until day " + untilDay);
        Polity.Prison prison = state.government.polity().prison;
        tell(player, id, "You are sentenced to detention until day " + untilDay + (prison == null
            ? ". The King has no prison; the sentence is recorded."
            : ". Serve it in the prison at " + prison.x() + " " + prison.y() + " " + prison.z() + "; leaving it is an offense."));
    }

    static void tell(ServerPlayer player, String id, String text) {
        player.sendSystemMessage(Component.literal("[" + id + "] " + text));
    }
}
