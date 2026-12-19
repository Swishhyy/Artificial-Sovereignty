package com.swishhyy.artificialsovereignty.world.settlement;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.swishhyy.artificialsovereignty.construction.JsonRead;
import com.swishhyy.artificialsovereignty.llm.DecisionField;
import java.util.Set;

/** "settle": a scouting King's choice of where to found its claim. Minecraft-free. */
public final class SettleField implements DecisionField {
    public static final String NAME = "settle";
    private static final Set<String> KEYS = Set.of("x", "z");

    /** A validated site column. */
    public record Site(int x, int z) {}

    @Override public String name() {
        return NAME;
    }

    @Override public String reference() {
        return "{\"x\":120,\"z\":-40} founds your claim centered on that column; only while you have not founded one yet"
            + " (see the founding observation). It must lie within the server's scouting radius of your spawn point,"
            + " within " + SettlementRecord.SETTLE_REACH + " blocks of where you stand, on solid ground and far enough from other kingdoms."
            + " Walk there first (kingBehavior with explore or travel); you can found only once.";
    }

    @Override public void validate(JsonElement value) {
        site(value);
    }

    public static Site site(JsonElement value) {
        JsonObject site = JsonRead.object(value, NAME);
        JsonRead.onlyKeys(site, KEYS, NAME);
        if (!site.has("x") || !site.has("z")) throw new IllegalArgumentException("settle needs both x and z, e.g. {\"x\":120,\"z\":-40}");
        return new Site(JsonRead.integer(site.get("x"), NAME + ".x", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL),
            JsonRead.integer(site.get("z"), NAME + ".z", -JsonRead.MAX_HORIZONTAL, JsonRead.MAX_HORIZONTAL));
    }
}
