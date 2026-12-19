package com.swishhyy.artificialsovereignty.farming;

/**
 * A rectangular field the King named, with the counts of its latest survey. The field is the columns
 * x1..x2, z1..z2 with soil at {@code y} and plants at {@code y + 1}. Minecraft-free.
 */
public final class FarmField {
    /** Largest side length, which bounds one survey to {@code MAX_SIDE * MAX_SIDE} columns. */
    public static final int MAX_SIDE = 32;

    public int x1, z1, x2, z2, y;
    public String dimension;
    /** The King's own note of what grows here; informational only. */
    public String crop = "";
    /** Game day of the last survey that reached a loaded column; -1 before the first. */
    public long surveyDay = -1;
    public int tilled, planted, mature, dry, untilled, unloaded;

    public FarmField() {}

    public FarmField(int x1, int z1, int x2, int z2, int y, String dimension, String crop) {
        this.x1 = Math.min(x1, x2);
        this.z1 = Math.min(z1, z2);
        this.x2 = Math.max(x1, x2);
        this.z2 = Math.max(z1, z2);
        this.y = y;
        this.dimension = dimension;
        this.crop = crop == null ? "" : crop;
    }

    public int columns() {
        return (x2 - x1 + 1) * (z2 - z1 + 1);
    }

    /** Whether a new layout describes the same ground, so survey history carries over. */
    public boolean sameGround(FarmField other) {
        return other != null && x1 == other.x1 && z1 == other.z1 && x2 == other.x2 && z2 == other.z2 && y == other.y
            && dimension.equals(other.dimension);
    }

    /** Carries the survey counts of the field this one replaces over the same ground. */
    public void keepSurvey(FarmField previous) {
        surveyDay = previous.surveyDay;
        tilled = previous.tilled;
        planted = previous.planted;
        mature = previous.mature;
        dry = previous.dry;
        untilled = previous.untilled;
        unloaded = previous.unloaded;
    }

    /**
     * Stores a survey and returns how many columns lost their tillage since the previous one (trampled or
     * dug up farmland), which is 0 for the first survey or when nothing was loaded.
     */
    public int record(long day, FieldCounts counts) {
        if (counts.unloaded() == columns()) {
            unloaded = counts.unloaded();
            return 0;
        }
        boolean first = surveyDay < 0;
        int lost = first ? 0 : Math.max(0, counts.untilled() - untilled - Math.max(0, unloaded - counts.unloaded()));
        surveyDay = day;
        tilled = counts.tilled();
        planted = counts.planted();
        mature = counts.mature();
        dry = counts.dry();
        untilled = counts.untilled();
        unloaded = counts.unloaded();
        return lost;
    }

    public String describe(long today) {
        String place = "x " + x1 + ".." + x2 + " z " + z1 + ".." + z2 + " y " + y + (crop.isEmpty() ? "" : " (" + crop + ")");
        if (surveyDay < 0) return place + ": not surveyed yet (only loaded fields near your King are surveyed)";
        return place + " day " + surveyDay + (surveyDay < today ? " (" + (today - surveyDay) + "d old)" : "") + ": "
            + tilled + " tilled, " + planted + " planted, " + mature + " mature, " + dry + " dry farmland, "
            + untilled + " not farmland" + (unloaded > 0 ? ", " + unloaded + " unloaded" : "");
    }

    /** One survey's column counts: tilled soil, planted (any crop), mature, unhydrated farmland, other ground, unloaded. */
    public record FieldCounts(int tilled, int planted, int mature, int dry, int untilled, int unloaded) {}
}
