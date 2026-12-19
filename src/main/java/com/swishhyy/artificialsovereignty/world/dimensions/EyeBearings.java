package com.swishhyy.artificialsovereignty.world.dimensions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Directions in which the kingdom's citizens saw thrown eyes of ender fly: only what a watcher sees, a compass
 * bearing from the throw point or that the eye sank nearby. Never a distance or structure position.
 * Minecraft-free so the bookkeeping is unit-testable.
 */
public final class EyeBearings {
    public static final int MAX_BEARINGS = 12;
    /** Bearings are rounded to this many degrees, roughly what an eye's flight lets a watcher judge. */
    public static final int BEARING_STEP = 5;
    /** A vanilla eye heads for the structure itself (and sinks) when it is at most this far away horizontally. */
    public static final double SINKS_WITHIN = 12;
    /** Game ticks between throws by one kingdom; each throw runs vanilla's structure search on the server thread. */
    public static final long THROW_COOLDOWN_TICKS = 100;

    public static final class Bearing {
        public String dimension;
        public int x, z;
        /** Degrees clockwise from north; -1 when the eye sank at the throw point. */
        public int degrees;
        public long day;
    }

    private List<Bearing> bearings = new ArrayList<>();
    public long lastThrowTick = Long.MIN_VALUE;

    public boolean coolingDown(long gameTime) {
        return lastThrowTick != Long.MIN_VALUE && gameTime - lastThrowTick < THROW_COOLDOWN_TICKS;
    }

    /** Records one throw; dx/dz point from the thrower to where vanilla aims the eye. Returns the stored bearing. */
    public Bearing record(String dimension, int x, int z, double dx, double dz, long day, long gameTime) {
        PortalMemory.validate(dimension, x, 0, z);
        Bearing bearing = new Bearing();
        bearing.dimension = dimension;
        bearing.x = x;
        bearing.z = z;
        bearing.degrees = Math.hypot(dx, dz) <= SINKS_WITHIN ? -1 : compass(dx, dz);
        bearing.day = day;
        list().add(bearing);
        while (list().size() > MAX_BEARINGS) list().removeFirst();
        lastThrowTick = gameTime;
        return bearing;
    }

    /** Clockwise degrees from north (negative z), rounded to {@link #BEARING_STEP}, 0-355. */
    public static int compass(double dx, double dz) {
        double degrees = Math.toDegrees(Math.atan2(dx, -dz));
        int rounded = (int) Math.round(degrees / BEARING_STEP) * BEARING_STEP;
        return Math.floorMod(rounded, 360);
    }

    public static String describe(Bearing bearing) {
        return bearing.degrees < 0 ? "sank here" : "flew " + bearing.degrees + "deg";
    }

    /** Newest first, e.g. "from 120,-40 flew 35deg (0d ago); from 300,10 sank here (0d ago)". */
    public String render(long today) {
        StringBuilder text = new StringBuilder();
        list().stream().sorted(Comparator.<Bearing>comparingLong(b -> b.day).reversed()).forEach(b ->
            text.append("from ").append(b.x).append(',').append(b.z)
                .append(b.dimension.equals("minecraft:overworld") ? "" : " in " + b.dimension)
                .append(' ').append(describe(b)).append(" (").append(today - b.day).append("d ago); "));
        return text.toString().strip();
    }

    public List<Bearing> bearings() {
        return List.copyOf(list());
    }

    /** Saves written before any eye was thrown can hold a null list. */
    private List<Bearing> list() {
        if (bearings == null) bearings = new ArrayList<>();
        return bearings;
    }
}
