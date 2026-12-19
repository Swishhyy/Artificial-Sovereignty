package com.swishhyy.artificialsovereignty.world.settlement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A newly spawned King's scouting before its claim is founded: where it spawned, when scouting ends,
 * the sites it surveyed and the site it chose. Saved with the kingdom; null in saves from before
 * scouting existed, which were founded at once. Minecraft-free so the bookkeeping is unit-testable.
 */
public final class SettlementRecord {
    public static final int MAX_CANDIDATES = 6;
    /** A new survey closer than this to a remembered one replaces it instead of adding another. */
    public static final int CANDIDATE_SPACING = 24;
    /** The King must stand within this many blocks of the site it chooses, so it has actually seen it. */
    public static final int SETTLE_REACH = 32;

    /** What a survey observed around one spot. Counts are blocks within the survey box. */
    public static final class Candidate {
        public int x, y, z;
        public String biome = "";
        public int logs, water, stone;
        /** Highest minus lowest surface in the survey square; small means flat. */
        public int relief;
        /** True when the spot has valid standing ground for founding. */
        public boolean ground;
        /** Why another kingdom is too close, or null. */
        public String crowded;
        public long day;
    }

    public boolean scouting;
    public String originDimension = "minecraft:overworld";
    public int originX, originZ;
    /** Overworld game time at which the claim is founded without a choice. */
    public long deadline;
    /** The site the King chose; founded on the next loaded pass. */
    public Integer orderX, orderZ;
    public List<Candidate> candidates = new ArrayList<>();

    public static SettlementRecord scouting(String dimension, int x, int z, long deadline) {
        SettlementRecord record = new SettlementRecord();
        record.scouting = true;
        record.originDimension = dimension;
        record.originX = x;
        record.originZ = z;
        record.deadline = deadline;
        return record;
    }

    public boolean expired(long gameTime) {
        return gameTime >= deadline;
    }

    public boolean withinRadius(int x, int z, int radius) {
        return Math.hypot(x - originX, z - originZ) <= radius;
    }

    public boolean hasOrder() {
        return orderX != null && orderZ != null;
    }

    public void order(int x, int z) {
        orderX = x;
        orderZ = z;
    }

    public void clearOrder() {
        orderX = null;
        orderZ = null;
    }

    /** Remembers a survey, replacing one within {@link #CANDIDATE_SPACING} and dropping the oldest past the cap. */
    public void note(Candidate candidate) {
        if (candidates == null) candidates = new ArrayList<>();
        candidates.removeIf(old -> Math.hypot(old.x - candidate.x, old.z - candidate.z) < CANDIDATE_SPACING);
        candidates.add(candidate);
        while (candidates.size() > MAX_CANDIDATES) candidates.removeFirst();
    }

    /** True when no remembered survey lies within {@link #CANDIDATE_SPACING} of (x, z). */
    public boolean unsurveyed(int x, int z) {
        return candidates == null || candidates.stream().noneMatch(old -> Math.hypot(old.x - x, old.z - z) < CANDIDATE_SPACING);
    }

    public void settled() {
        scouting = false;
        clearOrder();
        candidates = new ArrayList<>();
    }

    /** The King's observation while it scouts. */
    public String render(long gameTime, int radius) {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT,
            "your claim is not founded yet. You spawned at %d,%d (%s). Choose a site with \"settle\":{\"x\":X,\"z\":Z}"
                + " within %d blocks of your spawn point and within %d blocks of where you stand; until then you cannot"
                + " build, house or recruit. Without a choice the claim is founded where you stand (else at your spawn point) in %d minutes.",
            originX, originZ, originDimension, radius, SETTLE_REACH, Math.max(0, deadline - gameTime) / 1200));
        if (hasOrder()) text.append(" Chosen: ").append(orderX).append(',').append(orderZ).append(", founding when you are loaded there.");
        if (candidates != null && !candidates.isEmpty()) {
            text.append(" Spots you surveyed:");
            for (Candidate site : candidates) {
                text.append(String.format(Locale.ROOT, " [%d,%d y%d %s logs=%d water=%d stone=%d relief=%d %s%s]",
                    site.x, site.z, site.y, site.biome, site.logs, site.water, site.stone, site.relief,
                    site.ground ? "ground=ok" : "ground=unsuitable", site.crowded == null ? "" : " too close: " + site.crowded));
            }
        }
        return text.toString();
    }
}
