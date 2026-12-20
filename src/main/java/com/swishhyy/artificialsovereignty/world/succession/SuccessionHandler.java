package com.swishhyy.artificialsovereignty.world.succession;

import com.google.gson.JsonElement;
import com.swishhyy.artificialsovereignty.governance.Government;
import com.swishhyy.artificialsovereignty.military.Military;
import com.swishhyy.artificialsovereignty.military.Territory;
import com.swishhyy.artificialsovereignty.world.KingdomState;
import com.swishhyy.artificialsovereignty.world.SovereigntyGame;
import com.swishhyy.artificialsovereignty.world.decision.DecisionContext;
import com.swishhyy.artificialsovereignty.world.decision.DecisionHandler;
import com.swishhyy.artificialsovereignty.entity.Citizen;
import java.util.List;

/**
 * Applies the "succession" field. Heir and family must be living citizens of this kingdom, never the King.
 * Independence is checked completely here (server permission, vacant reserved slot, loaded ruler, square
 * inside our own claim) and carried out by {@link Secession} in the applier.
 */
public final class SuccessionHandler implements DecisionHandler {
    @Override public Runnable prepare(DecisionContext context, JsonElement value) {
        SuccessionField.Orders orders = SuccessionField.parse(value);
        KingdomState kingdom = context.kingdom();
        if (orders.heir() != null) citizen(kingdom, orders.heir(), "succession heir");
        if (orders.family() != null) for (String member : orders.family()) citizen(kingdom, member, "succession family member");
        Runnable independence = orders.independence() == null ? () -> {} : independence(context, orders.independence());
        return () -> {
            if (orders.heirGiven()) kingdom.succession().heir = orders.heir();
            if (orders.family() != null) kingdom.succession().family = orders.family().isEmpty() ? null : orders.family();
            independence.run();
        };
    }

    private static Runnable independence(DecisionContext context, SuccessionField.Independence order) {
        Realm realm = SovereigntyGame.realm();
        if (realm == null) throw new IllegalArgumentException("succession.independence: no world is running");
        SuccessionSettings settings = realm.succession();
        KingdomState kingdom = context.kingdom();
        if (!settings.allowSecession()) throw new IllegalArgumentException("succession.independence: the server does not allow secession");
        if (!ReservedSlots.vacant(settings, context.config(), context.kingdoms(), order.slot()))
            throw new IllegalArgumentException("succession.independence: " + order.slot() + " is not a vacant reserved King slot; vacant: "
                + ReservedSlots.vacant(settings, context.config(), context.kingdoms()));
        citizen(kingdom, order.ruler(), "succession.independence.ruler");
        for (String member : order.citizens()) citizen(kingdom, member, "succession.independence.citizens");
        if (kingdom.military != null && kingdom.military.ceded.size() >= Military.MAX_AREAS)
            throw new IllegalArgumentException("succession.independence: you have already given up " + Military.MAX_AREAS + " areas");
        Citizen ruler = realm.loaded(context.server(), order.ruler());
        if (ruler == null || !ruler.isAlive()) throw new IllegalArgumentException("succession.independence: the ruler is not loaded");
        String dimension = ruler.level().dimension().identifier().toString();
        int x = ruler.blockPosition().getX();
        int z = ruler.blockPosition().getZ();
        int radius = Math.min(kingdom.government.radius, context.config().world().maxClaimRadius());
        boolean inside = kingdom.claimEstablished && radius >= order.radius() && dimension.equals(kingdom.kingDimension)
            && Government.contains(kingdom.centerX, kingdom.centerZ, x, z, radius - order.radius())
            && Territory.contains(kingdom.military, true, dimension, x, z);
        if (!inside) throw new IllegalArgumentException("succession.independence: a half-width " + order.radius() + " square around the ruler must lie inside your claim");
        if (Government.contains(x, z, kingdom.centerX, kingdom.centerZ, order.radius()))
            throw new IllegalArgumentException("succession.independence: the new realm may not include your claim's center");
        List<String> followers = order.citizens();
        return () -> Secession.split(context.server(), realm, context.kingId(), kingdom, order.slot(), ruler, followers,
            order.radius(), true, "independence");
    }

    private static void citizen(KingdomState kingdom, String uuid, String field) {
        if (kingdom.workers.stream().noneMatch(worker -> uuid.equals(worker.uuid)))
            throw new IllegalArgumentException(field + " " + uuid + " is not one of your citizens");
    }
}
