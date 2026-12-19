package com.swishhyy.artificialsovereignty.world.mining;

import com.swishhyy.artificialsovereignty.world.KingdomState;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Extraction sites a King has designated (mines, quarries, tree farms, pits) with what citizens
 * actually took from them and what a survey last saw. Minecraft-free and persisted per kingdom.
 */
public final class ExtractionSites {
    public static final int MAX_SITES = 16;
    /** Citizens working a site must be this close to its recorded position. */
    public static final int SITE_RADIUS = 48;

    public enum Status {
        ACTIVE, DEPLETED, ABANDONED;

        public static Status parse(String value) {
            try {
                return valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                throw new IllegalArgumentException("status must be active, depleted or abandoned");
            }
        }

        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Site {
        public String kind;
        public int x, y, z;
        public String dimension;
        /** Block ID the site is for, or null for "any ore". */
        public String resource;
        public String note = "";
        public Status status = Status.ACTIVE;
        public long blocksMined;
        public long resourceMined;
        /** Exposed resource blocks the last survey saw; -1 before any survey. */
        public int lastSurveyRemaining = -1;
        public long lastSurveyDay = -1;
        public long lastWorkedDay = -1;
        public long createdDay;

        public boolean matches(String blockId, boolean ore) {
            return resource == null ? ore : resource.equals(blockId);
        }
    }

    private Map<String, Site> sites = new TreeMap<>();

    public static ExtractionSites of(KingdomState kingdom) {
        if (kingdom.extraction == null) kingdom.extraction = new ExtractionSites();
        if (kingdom.extraction.sites == null) kingdom.extraction.sites = new TreeMap<>();
        return kingdom.extraction;
    }

    public Map<String, Site> sites() {
        return Collections.unmodifiableMap(sites);
    }

    public Site get(String name) {
        return sites.get(name);
    }

    /** Creates or redefines a site; redefining resets its records because it describes a new place. */
    public void define(String name, Site site) {
        if (!sites.containsKey(name) && sites.size() >= MAX_SITES)
            throw new IllegalArgumentException("Site limit " + MAX_SITES + " reached; forget one first");
        sites.put(name, site);
    }

    public boolean forget(String name) {
        return sites.remove(name) != null;
    }

    public void setStatus(String name, Status status) {
        Site site = sites.get(name);
        if (site == null) throw new IllegalArgumentException("Unknown site " + name);
        site.status = status;
    }

    /** The site a citizen may work, or an exception explaining why not. */
    public Site workable(String name) {
        Site site = sites.get(name);
        if (site == null) throw new IllegalArgumentException("Unknown site " + name);
        if (site.status != Status.ACTIVE) throw new IllegalArgumentException("Site " + name + " is " + site.status.label());
        return site;
    }

    public static void recordMined(Site site, String blockId, boolean ore, long day) {
        site.blocksMined++;
        if (site.matches(blockId, ore)) site.resourceMined++;
        site.lastWorkedDay = day;
    }

    /**
     * A survey that sees no exposed resource marks the site depleted; one that sees some makes a
     * depleted site active again. Abandonment is the King's decision and is never changed here.
     */
    public static void recordSurvey(Site site, int remaining, long day) {
        site.lastSurveyRemaining = remaining;
        site.lastSurveyDay = day;
        if (site.status == Status.ABANDONED) return;
        site.status = remaining == 0 ? Status.DEPLETED : Status.ACTIVE;
    }

    public String render(long today) {
        StringBuilder text = new StringBuilder();
        sites.forEach((name, s) -> text.append(name).append(" (").append(s.kind).append(' ')
            .append(s.resource == null ? "ores" : s.resource).append(") ").append(s.x).append(',').append(s.y).append(',').append(s.z)
            .append(' ').append(s.status.label()).append(", mined ").append(s.blocksMined).append(" blocks / ")
            .append(s.resourceMined).append(" resource")
            .append(s.lastSurveyDay < 0 ? ", never surveyed" : ", survey saw " + s.lastSurveyRemaining + " exposed " + (today - s.lastSurveyDay) + "d ago")
            .append(s.lastWorkedDay < 0 ? "" : ", worked " + (today - s.lastWorkedDay) + "d ago").append("; "));
        return text.toString().strip();
    }
}
